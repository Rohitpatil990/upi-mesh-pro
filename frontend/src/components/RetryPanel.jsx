import React from 'react'

const STATUS = {
  RETRYING: 'pill-warn',
  SETTLED: 'pill-success',
  PERMANENTLY_FAILED: 'pill-danger'
}

export default function RetryPanel({ items, stats }) {
  return (
    <div className="card h-[420px] flex flex-col">
      <div className="flex items-center justify-between mb-3">
        <h3 className="text-base font-semibold">🔁 Retry Queue</h3>
        {stats && (
          <div className="text-xs text-muted">
            <span className="text-accent font-semibold">{stats.queueDepth}</span> pending ·
            <span className="text-success ml-1">{stats.totalSuccesses}</span> ok ·
            <span className="text-danger ml-1">{stats.totalPermFailures}</span> failed
          </div>
        )}
      </div>
      <div className="overflow-y-auto flex-1 space-y-2 pr-1">
        {items.length === 0 && (
          <div className="text-xs text-muted text-center py-6">Retry queue empty</div>
        )}
        {items.map(item => (
          <div key={item.id} className="bg-bg/40 border border-line/60 rounded-lg p-3">
            <div className="flex items-center justify-between mb-1">
              <span className="font-mono text-[11px] text-accent">
                {item.packetHash?.substring(0, 16)}…
              </span>
              <span className={`pill ${STATUS[item.status] || 'pill-muted'}`}>{item.status}</span>
            </div>
            <div className="text-[11px] text-muted">
              attempts <span className="text-white">{item.attempts}</span> ·
              next <span className="text-white">{new Date(item.nextAttemptAt).toLocaleTimeString()}</span>
            </div>
            {item.lastError && (
              <div className="text-[10px] text-danger mt-1 truncate">{item.lastError}</div>
            )}
          </div>
        ))}
      </div>
    </div>
  )
}
