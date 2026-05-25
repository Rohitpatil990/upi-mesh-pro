import React, { useState } from 'react'
import Api from '../services/api'

export default function ActionsBar({ onChange }) {
  const [busy, setBusy] = useState(false)

  const run = async (fn, label) => {
    setBusy(true)
    try {
      await fn()
      onChange?.(label)
    } finally { setBusy(false) }
  }

  return (
    <div className="card">
      <h3 className="text-base font-semibold mb-3">⚡ Mesh Controls</h3>
      <div className="grid grid-cols-3 gap-2">
        <button disabled={busy} onClick={() => run(Api.gossip, 'GOSSIP')}
                className="btn btn-ghost">🔄 Gossip Round</button>
        <button disabled={busy} onClick={() => run(Api.flush, 'FLUSH')}
                className="btn btn-ghost">📡 Flush Bridges</button>
        <button disabled={busy} onClick={() => run(Api.reset, 'RESET')}
                className="btn btn-ghost">♻️ Reset Mesh</button>
      </div>
      <p className="text-xs text-muted mt-3">
        <strong>Flow:</strong> Compose → Gossip 2-3 times → Flush. Bridges relay to backend; idempotency drops duplicates.
      </p>
    </div>
  )
}
