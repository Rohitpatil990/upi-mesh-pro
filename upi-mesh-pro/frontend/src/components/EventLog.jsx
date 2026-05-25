import React from 'react'

const TYPE_COLOR = {
  SETTLED: 'pill-success',
  DUPLICATE: 'pill-info',
  FRAUD_FLAGGED: 'pill-danger',
  FRAUD_EVENT: 'pill-warn',
  GOSSIP_ROUND: 'pill-muted',
  PACKET_INJECTED: 'pill-info',
  RETRY_ENQUEUED: 'pill-warn',
  RETRY_SUCCESS: 'pill-success',
  RETRY_FAILED: 'pill-danger',
  RETRY_EXHAUSTED: 'pill-danger',
  MESH_RESET: 'pill-muted',
  HELLO: 'pill-info'
}

export default function EventLog({ events }) {
  return (
    <div className="card h-[460px] flex flex-col">
      <div className="flex justify-between mb-3">
        <h3 className="text-base font-semibold">📡 Live Event Stream</h3>
        <span className="text-xs text-muted">{events.length} events</span>
      </div>
      <div className="overflow-y-auto flex-1 space-y-2 pr-1">
        {events.length === 0 && <div className="text-xs text-muted text-center py-6">Waiting for events…</div>}
        {events.map((e, i) => (
          <div key={i} className="bg-bg/40 border border-line/50 rounded-lg p-2.5 animate-fade-in">
            <div className="flex items-center justify-between">
              <span className={`pill ${TYPE_COLOR[e.type] || 'pill-muted'}`}>{e.type}</span>
              <span className="text-[10px] text-muted font-mono">
                {new Date(e.timestamp).toLocaleTimeString()}
              </span>
            </div>
            {renderData(e)}
          </div>
        ))}
      </div>
    </div>
  )
}

function renderData(e) {
  if (!e.data) return null
  const d = e.data
  if (e.type === 'SETTLED') return (
    <div className="text-xs mt-1.5 text-muted">
      <span className="text-white font-mono">{d.sender}</span> → <span className="text-white font-mono">{d.receiver}</span>
      &nbsp;₹{d.amount} via {d.bridge} <span className="text-accent">·{d.hops} hops</span>
    </div>
  )
  if (e.type === 'FRAUD_FLAGGED') return (
    <div className="text-xs mt-1.5 text-danger">
      score={d.score} {d.level} · {d.reasons?.join(', ')}
    </div>
  )
  if (e.type === 'GOSSIP_ROUND') return (
    <div className="text-xs mt-1.5 text-muted">
      round #{d.round} · {d.transfers} packet transfers · {d.latencyMs}ms
    </div>
  )
  if (e.type === 'DUPLICATE') return (
    <div className="text-xs mt-1.5 text-accent font-mono">
      hash {d.packetHash?.substring(0, 16)}… via {d.bridge}
    </div>
  )
  if (e.type === 'RETRY_ENQUEUED' || e.type === 'RETRY_EXHAUSTED') return (
    <div className="text-xs mt-1.5 text-warning">
      {d.error || d.lastError || `attempt #${d.attempts}`}
    </div>
  )
  return null
}
