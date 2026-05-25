import React from 'react'

const SEV = {
  LOW: 'pill-success', MEDIUM: 'pill-warn', HIGH: 'pill-danger', CRITICAL: 'pill-danger'
}

export default function FraudPanel({ events }) {
  return (
    <div className="card h-[420px] flex flex-col">
      <h3 className="text-base font-semibold mb-3">🚨 Fraud Detection Events</h3>
      <div className="overflow-y-auto flex-1 space-y-2 pr-1">
        {events.length === 0 && (
          <div className="text-xs text-muted text-center py-6">No fraud events detected</div>
        )}
        {events.map(e => (
          <div key={e.id} className="bg-bg/40 border border-line/60 rounded-lg p-3 animate-fade-in">
            <div className="flex items-center justify-between mb-1">
              <span className="font-semibold text-xs">{e.eventType}</span>
              <span className={`pill ${SEV[e.severity] || 'pill-muted'}`}>{e.severity}</span>
            </div>
            <div className="text-[11px] text-muted mb-1">{e.details}</div>
            <div className="text-[10px] text-muted font-mono">
              {e.deviceId && <>device <span className="text-accent">{e.deviceId}</span> · </>}
              {e.senderVpa && <>sender <span className="text-accent">{e.senderVpa}</span> · </>}
              {new Date(e.createdAt).toLocaleTimeString()}
            </div>
          </div>
        ))}
      </div>
    </div>
  )
}
