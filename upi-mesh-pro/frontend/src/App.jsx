import React, { useEffect, useState, useCallback } from 'react'
import Api from './services/api'
import useWebSocket from './hooks/useWebSocket'
import StatCard from './components/StatCard'
import MeshGraph from './components/MeshGraph'
import EventLog from './components/EventLog'
import PaymentForm from './components/PaymentForm'
import ActionsBar from './components/ActionsBar'
import TransactionTable from './components/TransactionTable'
import FraudPanel from './components/FraudPanel'
import RetryPanel from './components/RetryPanel'
import AccountTable from './components/AccountTable'
import AnalyticsCharts from './components/AnalyticsCharts'

export default function App() {
  const [meshState, setMeshState]   = useState(null)
  const [accounts, setAccounts]     = useState([])
  const [transactions, setTxs]      = useState([])
  const [fraudEvents, setFraud]     = useState([])
  const [retryItems, setRetryItems] = useState([])
  const [retryStats, setRetryStats] = useState(null)
  const [analytics, setAnalytics]   = useState(null)

  const { events, connected } = useWebSocket('/ws/events')

  const refresh = useCallback(async () => {
    try {
      const [mesh, accs, txs, fraud, retry, retryStat, analytic] = await Promise.all([
        Api.meshState(), Api.accounts(), Api.transactions(),
        Api.fraud(), Api.retryQueue(), Api.retryStats(), Api.analytics()
      ])
      setMeshState(mesh.data)
      setAccounts(accs.data)
      setTxs(txs.data)
      setFraud(fraud.data)
      setRetryItems(retry.data)
      setRetryStats(retryStat.data)
      setAnalytics(analytic.data)
    } catch (e) { console.error('refresh failed', e) }
  }, [])

  useEffect(() => {
    refresh()
    const t = setInterval(refresh, 4000)
    return () => clearInterval(t)
  }, [refresh])

  useEffect(() => {
    if (events.length > 0) {
      const top = events[0]
      if (['SETTLED','DUPLICATE','FRAUD_FLAGGED','RETRY_SUCCESS','RETRY_FAILED','RETRY_ENQUEUED','MESH_RESET'].includes(top.type)) {
        refresh()
      }
    }
  }, [events, refresh])

  return (
    <div className="min-h-screen p-4 md:p-6 max-w-[1600px] mx-auto">
      {/* Header */}
      <header className="flex items-center justify-between mb-6">
        <div>
          <h1 className="text-3xl md:text-4xl font-extrabold bg-gradient-to-r from-accent to-accent2 bg-clip-text text-transparent">
            🛰️ UPI Mesh Pro
          </h1>
          <p className="text-muted text-sm">Offline-First · Mesh-Routed · End-to-End Encrypted · Production-Grade Fintech</p>
        </div>
        <div className="flex items-center gap-3">
          <span className={`pill ${connected ? 'pill-success' : 'pill-danger'}`}>
            {connected ? '🟢 LIVE' : '🔴 OFFLINE'}
          </span>
          <a href="/swagger-ui.html" target="_blank" className="btn btn-ghost text-xs">📚 API Docs</a>
        </div>
      </header>

      {/* KPI strip */}
      {analytics && (
        <div className="grid grid-cols-2 md:grid-cols-4 lg:grid-cols-6 gap-3 mb-5">
          <StatCard icon="✅" label="Settled" value={analytics.totalSettled} color="success" />
          <StatCard icon="♻️" label="Duplicates Dropped" value={analytics.totalDuplicates} color="accent" />
          <StatCard icon="⚠️" label="Rejected" value={analytics.totalRejected} color="warning" />
          <StatCard icon="⛔" label="Invalid" value={analytics.totalInvalid} color="danger" />
          <StatCard icon="🔁" label="Retry Depth" value={analytics.retryQueueDepth} color="accent" />
          <StatCard icon="🚨" label="Fraud (1h)" value={analytics.fraudEventsLastHour} color="danger" />
        </div>
      )}

      {/* Mesh + Events */}
      <div className="grid lg:grid-cols-3 gap-4 mb-5">
        <div className="lg:col-span-2"><MeshGraph state={meshState} events={events} /></div>
        <EventLog events={events} />
      </div>

      {/* Controls */}
      <div className="grid md:grid-cols-2 gap-4 mb-5">
        <PaymentForm accounts={accounts} onInjected={refresh} />
        <ActionsBar onChange={refresh} />
      </div>

      {/* Tables row */}
      <div className="grid lg:grid-cols-3 gap-4 mb-5">
        <div className="lg:col-span-2"><TransactionTable rows={transactions} /></div>
        <AccountTable accounts={accounts} />
      </div>

      {/* Fraud + Retry */}
      <div className="grid md:grid-cols-2 gap-4 mb-5">
        <FraudPanel events={fraudEvents} />
        <RetryPanel items={retryItems} stats={retryStats} />
      </div>

      {/* Charts */}
      <AnalyticsCharts analytics={analytics} />

      <footer className="text-center text-muted text-xs mt-8 py-4">
        UPI Mesh Pro v1.0.0 · Built with Spring Boot, React, WebSockets · End-to-End encrypted with RSA-2048 + AES-256-GCM
      </footer>
    </div>
  )
}
