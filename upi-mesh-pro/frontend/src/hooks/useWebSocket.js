import { useEffect, useRef, useState } from 'react'

/**
 * Connects to the live event stream and accumulates events.
 * Auto-reconnects with exponential backoff.
 */
export default function useWebSocket(url = `ws://${window.location.host}/ws/events`) {
  const [events, setEvents] = useState([])
  const [connected, setConnected] = useState(false)
  const reconnectAttempts = useRef(0)
  const wsRef = useRef(null)

  useEffect(() => {
    let active = true
    let timer

    const connect = () => {
      if (!active) return
      const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
      const fullUrl = url.startsWith('ws') ? url : `${proto}//${window.location.host}${url}`
      const ws = new WebSocket(fullUrl)
      wsRef.current = ws
      ws.onopen = () => { setConnected(true); reconnectAttempts.current = 0 }
      ws.onmessage = e => {
        try {
          const m = JSON.parse(e.data)
          setEvents(prev => [m, ...prev].slice(0, 200))
        } catch {}
      }
      ws.onclose = () => {
        setConnected(false)
        if (!active) return
        const delay = Math.min(15000, 500 * Math.pow(2, reconnectAttempts.current++))
        timer = setTimeout(connect, delay)
      }
      ws.onerror = () => { try { ws.close() } catch {} }
    }
    connect()
    return () => {
      active = false
      clearTimeout(timer)
      try { wsRef.current?.close() } catch {}
    }
  }, [url])

  return { events, connected, clearEvents: () => setEvents([]) }
}
