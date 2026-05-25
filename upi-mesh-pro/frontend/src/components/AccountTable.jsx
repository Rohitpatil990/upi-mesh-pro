import React from 'react'

export default function AccountTable({ accounts }) {
  return (
    <div className="card">
      <h3 className="text-base font-semibold mb-3">💼 Accounts &amp; Balances</h3>
      <div className="space-y-2">
        {accounts.map(a => (
          <div key={a.vpa} className="flex items-center justify-between bg-bg/40 border border-line/50 rounded-lg px-3 py-2">
            <div>
              <div className="text-sm font-semibold">{a.displayName}</div>
              <div className="text-[10px] text-muted font-mono">{a.vpa}</div>
            </div>
            <div className="text-right">
              <div className="text-base font-mono font-bold text-accent">₹{Number(a.balance).toLocaleString()}</div>
              <div className="text-[10px] text-muted">limit ₹{Number(a.dailyLimit).toLocaleString()}</div>
            </div>
          </div>
        ))}
      </div>
    </div>
  )
}
