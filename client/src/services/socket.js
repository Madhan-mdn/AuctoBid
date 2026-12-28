import { Client } from '@stomp/stompjs'

const API_URL = (import.meta.env.VITE_API_URL || '/api').replace(/\/+$/, '')

function resolveBrokerUrl() {
  if (/^https?:\/\//i.test(API_URL)) {
    const base = API_URL.replace(/\/api$/i, '').replace(/^http/i, 'ws')
    return `${base}/ws`
  }
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${protocol}//${window.location.host}/ws`
}

class StompSocketAdapter {
  constructor(token) {
    this.token = token
    this.listeners = new Map()
    this.subscriptions = new Map()
    this.joinedAuctions = new Set()
    this.connected = false

    this.client = new Client({
      brokerURL: resolveBrokerUrl(),
      connectHeaders: token ? { Authorization: `Bearer ${token}` } : {},
      reconnectDelay: 2000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        this.connected = true
        this.syncSubscriptions()
        this.dispatch('connect')
      },
      onDisconnect: () => {
        this.connected = false
        this.clearSubscriptions()
        this.dispatch('disconnect')
      },
      onWebSocketClose: () => {
        if (this.connected) {
          this.connected = false
          this.clearSubscriptions()
          this.dispatch('disconnect')
        }
      },
    })

    this.client.activate()
  }

  on(event, handler) {
    if (!this.listeners.has(event)) {
      this.listeners.set(event, new Set())
    }
    this.listeners.get(event).add(handler)
    if (this.connected) {
      this.syncSubscriptions()
    }
  }

  off(event, handler) {
    const set = this.listeners.get(event)
    if (!set) return
    if (handler) {
      set.delete(handler)
    } else {
      set.clear()
    }
    if (set.size === 0) {
      this.listeners.delete(event)
    }
  }

  emit(event, payload) {
    if (event === 'join:auction') {
      const id = Number(payload)
      if (Number.isInteger(id) && id > 0) {
        this.joinedAuctions.add(id)
        if (this.connected) {
          this.subscribeAuction(id)
        }
      }
    } else if (event === 'leave:auction') {
      const id = Number(payload)
      if (Number.isInteger(id) && id > 0) {
        this.joinedAuctions.delete(id)
        const key = `auction:${id}`
        const sub = this.subscriptions.get(key)
        if (sub) {
          sub.unsubscribe()
          this.subscriptions.delete(key)
        }
      }
    }
  }

  dispatch(event, data) {
    const set = this.listeners.get(event)
    if (!set) return
    set.forEach((handler) => {
      try {
        handler(data)
      } catch {
        // isolate listener errors
      }
    })
  }

  syncSubscriptions() {
    if (!this.connected || !this.client.connected) return

    this.joinedAuctions.forEach((id) => this.subscribeAuction(id))

    if (this.listeners.has('activity:bid') && !this.subscriptions.has('activity')) {
      const sub = this.client.subscribe('/topic/activity', (msg) => {
        this.dispatch('activity:bid', JSON.parse(msg.body))
      })
      this.subscriptions.set('activity', sub)
    }

    if (this.token && this.listeners.has('notification:new') && !this.subscriptions.has('notifications')) {
      const sub = this.client.subscribe('/user/queue/notifications', (msg) => {
        this.dispatch('notification:new', JSON.parse(msg.body))
      })
      this.subscriptions.set('notifications', sub)
    }

    if (this.token && this.listeners.has('auction:created') && !this.subscriptions.has('admins')) {
      const sub = this.client.subscribe('/topic/admins', (msg) => {
        const body = JSON.parse(msg.body)
        if (body.type === 'auction:created') {
          this.dispatch('auction:created', body.auction)
        } else if (body.type === 'auction:ended') {
          this.dispatch('auction:ended', body)
        }
      })
      this.subscriptions.set('admins', sub)
    }
  }

  subscribeAuction(id) {
    const key = `auction:${id}`
    if (this.subscriptions.has(key) || !this.client.connected) return
    const sub = this.client.subscribe(`/topic/auctions/${id}`, (msg) => {
      const body = JSON.parse(msg.body)
      if (body.type === 'bid:new') {
        this.dispatch('bid:new', { auction: body.auction, bid: body.bid })
      } else if (body.type === 'auction:ended') {
        this.dispatch('auction:ended', body)
      }
    })
    this.subscriptions.set(key, sub)
  }

  clearSubscriptions() {
    this.subscriptions.forEach((sub) => {
      try {
        sub.unsubscribe()
      } catch {
        // ignore
      }
    })
    this.subscriptions.clear()
  }

  disconnect() {
    this.clearSubscriptions()
    this.joinedAuctions.clear()
    this.listeners.clear()
    this.connected = false
    this.client.deactivate()
  }
}

let socket = null
let activeToken = null

export function connectSocket(token = null) {
  if (socket && activeToken === token) {
    return socket
  }

  if (socket) {
    socket.disconnect()
    socket = null
  }

  activeToken = token
  socket = new StompSocketAdapter(token)
  return socket
}

export function disconnectSocket() {
  if (socket) {
    socket.disconnect()
    socket = null
    activeToken = null
  }
}
