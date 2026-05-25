import React from 'react'

const STATUS_PILL = {
  SETTLED: 'pill-success',
  DUPLICATE: 'pill-info',
  REJECTED: 'pill-warn',
  INVALID: 'pill-danger',
  RETRYING: 'pill-warn'
}
const RISK_PILL = {
  LOW: 'pill-success',
  MEDIUM: 'pill-warn',
  HIGH: 'pill-danger',
  CRITICAL: 'pill-danger'
}

export default function TransactionTable({ rows }) {
  return (
    <div className="card">
      <div className="flex items-center justify-between mb-3">
        <h3 className="text-base font-semibold">📜 Transaction Ledger</h3>
        <span className="text-xs text-muted">{rows.length} most recent</span>
      </div>
      <div className="overflow-auto max-h-[460px]">
        <table className="w-full text-xs">
          <thead className="sticky top-0 bg-panel">
            <tr className="text-left border-b border-line">
              <Th>ID</Th><Th>Sender</Th><Th>Receiver</Th><Th>Amount</Th>
              <Th>Status</Th><Th>Risk</Th><Th>Bridge</Th><Th>Hops</Th><Th>Time</Th>
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 && (
              <tr><td colSpan={9} className="text-center text-muted py-6">No transactions yet</td></tr>
            )}
            {rows.map(t => (
              <tr key={t.id} className="border-b border-line/40 hover:bg-bg/40">
                <Td><span className="font-mono">#{t.id}</span></Td>
                <Td>{t.senderVpa}</Td>
                <Td>{t.receiverVpa}</Td>
                <Td className="font-mono">₹{t.amount}</Td>
                <Td><span className={`pill ${STATUS_PILL[t.status] || 'pill-muted'}`}>{t.status}</span></Td>
                <Td><span className={`pill ${RISK_PILL[t.riskLevel] || 'pill-muted'}`}>
                  {t.riskLevel} ({t.riskScore})
                </span></Td>
                <Td className="text-muted">{t.bridgeNodeId}</Td>
                <Td className="text-center">{t.hopCount ?? '-'}</Td>
                <Td className="text-muted font-mono">{new Date(t.settledAt).toLocaleTimeString()}</Td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}

const Th = ({ children }) => <th className="py-2 px-2 font-semibold text-muted">{children}</th>
const Td = ({ children, ...p }) => <td className="py-2 px-2" {...p}>{children}</td>
