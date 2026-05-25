import React, { useState } from 'react'
import Api from '../services/api'

export default function PaymentForm({ accounts, onInjected }) {
  const [busy, setBusy] = useState(false)
  const [msg, setMsg] = useState(null)
  const [form, setForm] = useState({
    senderVpa: 'alice@upimesh',
    receiverVpa: 'bob@upimesh',
    amount: 500,
    pin: '1234',
    note: '',
    ttl: 6,
    senderDeviceId: 'phone-alice'
  })

  const set = (k, v) => setForm(prev => ({ ...prev, [k]: v }))

  const submit = async () => {
    setBusy(true); setMsg(null)
    try {
      const r = await Api.sendPayment(form)
      setMsg({ ok: true, text: `Packet ${r.data.packetId.substring(0, 8)}… injected` })
      onInjected?.()
    } catch (e) {
      setMsg({ ok: false, text: e.response?.data?.message || e.message })
    } finally { setBusy(false) }
  }

  const inputClass = "bg-bg border border-line rounded-md px-2.5 py-1.5 text-sm w-full text-white focus:border-accent focus:outline-none"

  return (
    <div className="card">
      <h3 className="text-base font-semibold mb-3">💸 Compose Offline Payment</h3>
      <div className="grid grid-cols-2 gap-3">
        <Field label="From">
          <select className={inputClass} value={form.senderVpa} onChange={e => set('senderVpa', e.target.value)}>
            {accounts.map(a => <option key={a.vpa} value={a.vpa}>{a.displayName} ({a.vpa})</option>)}
          </select>
        </Field>
        <Field label="To">
          <select className={inputClass} value={form.receiverVpa} onChange={e => set('receiverVpa', e.target.value)}>
            {accounts.map(a => <option key={a.vpa} value={a.vpa}>{a.displayName} ({a.vpa})</option>)}
          </select>
        </Field>
        <Field label="Amount ₹">
          <input className={inputClass} type="number" value={form.amount} onChange={e => set('amount', e.target.value)} />
        </Field>
        <Field label="PIN">
          <input className={inputClass} type="password" value={form.pin} onChange={e => set('pin', e.target.value)} />
        </Field>
        <Field label="TTL hops">
          <input className={inputClass} type="number" min={1} max={20} value={form.ttl} onChange={e => set('ttl', +e.target.value)} />
        </Field>
        <Field label="Sender Device">
          <input className={inputClass} value={form.senderDeviceId} onChange={e => set('senderDeviceId', e.target.value)} />
        </Field>
      </div>
      <button disabled={busy} onClick={submit} className="btn btn-primary mt-4 w-full disabled:opacity-50">
        {busy ? 'Encrypting + injecting…' : '📤 Inject into Mesh'}
      </button>
      {msg && (
        <div className={`mt-3 text-xs ${msg.ok ? 'text-success' : 'text-danger'}`}>{msg.text}</div>
      )}
    </div>
  )
}

function Field({ label, children }) {
  return <div>
    <div className="label mb-1">{label}</div>
    {children}
  </div>
}
