import React, { useMemo, useEffect, useState } from 'react'
import ReactFlow, { Background, MarkerType, Controls, MiniMap } from 'reactflow'
import 'reactflow/dist/style.css'

/**
 * Live mesh-topology graph. Devices are nodes; "in radio range" relations
 * are edges. Bridge nodes get a special glow.
 */
export default function MeshGraph({ state, events }) {
  const flashEdges = useFlashEdges(events)

n  const { nodes, edges } = useMemo(() => {
    if (!state) return { nodes: [], edges: [] }
    const center = { x: 400, y: 250 }
    const radius = 200
    const n = state.devices.length
    const nodeMap = state.devices.map((d, i) => {
      const angle = (i / n) * Math.PI * 2 - Math.PI / 2
      const x = center.x + Math.cos(angle) * radius
      const y = center.y + Math.sin(angle) * radius
      const isBridge = d.hasInternet
      const blocked = d.blocked
      const bg = blocked ? '#7f1d1d' : isBridge ? '#0e7490' : '#1d2547'
      const border = blocked ? '#ef4444' : isBridge ? '#22d3ee' : d.trustScore < 60 ? '#f59e0b' : '#7b61ff'
      return {
        id: d.deviceId,
        position: { x, y },
        data: {
          label: (
            <div style={{ textAlign: 'center', minWidth: 100 }}>
              <div style={{ fontSize: 11, fontWeight: 700 }}>{d.label}</div>
              <div style={{ fontSize: 9, opacity: 0.8 }}>{d.role}</div>
              <div style={{ fontSize: 10, marginTop: 4 }}>
                <span style={{ color: '#7ab8ff' }}>📦 {d.packetsHeld}</span>
                {' · '}
                <span style={{ color: d.trustScore > 60 ? '#22c55e' : '#f59e0b' }}>🛡 {d.trustScore}</span>
              </div>
              {isBridge && <div style={{ fontSize: 9, color: '#22d3ee', marginTop: 2 }}>🌐 BRIDGE</div>}
              {blocked && <div style={{ fontSize: 9, color: '#ef4444', marginTop: 2 }}>⛔ BLOCKED</div>}
            </div>
          )
        },
        style: {
          background: bg,
          color: '#fff',
          border: `2px solid ${border}`,
          borderRadius: 12,
          padding: 8,
          width: 130,
          boxShadow: isBridge ? '0 0 25px rgba(34, 211, 238, 0.5)' : 'none'
        }
      }
    })
    const eds = state.edges.map((e, i) => {
      const flashing = flashEdges.has(`${e.fromDeviceId}|${e.toDeviceId}`) ||
                       flashEdges.has(`${e.toDeviceId}|${e.fromDeviceId}`)
      return {
        id: `e${i}`,
        source: e.fromDeviceId,
        target: e.toDeviceId,
        animated: flashing,
        style: {
          stroke: flashing ? '#00d4ff' : '#232a4d',
          strokeWidth: flashing ? 2.5 : 1
        },
        markerEnd: { type: MarkerType.ArrowClosed, color: flashing ? '#00d4ff' : '#232a4d' }
      }
    })
    return { nodes: nodeMap, edges: eds }
  }, [state, flashEdges])

  // Keep last-known topology so UI doesn't go blank on transient disconnects
  const [lastTopo, setLastTopo] = useState({ nodes: [], edges: [], ts: 0 })
  useEffect(() => {
    if ((nodes && nodes.length) || (edges && edges.length)) {
      setLastTopo({ nodes, edges, ts: Date.now() })
    }
  }, [nodes, edges])

  const displayNodes = (nodes && nodes.length) ? nodes : lastTopo.nodes
  const displayEdges = (edges && edges.length) ? edges : lastTopo.edges
  const hasNodes = displayNodes.length > 0 || displayEdges.length > 0

n  const lastAgeSec = lastTopo.ts ? Math.round((Date.now() - lastTopo.ts) / 1000) : null

n  return (
    <div className="card h-[460px]">
      <div className="flex justify-between items-center mb-2">
        <h3 className="text-base font-semibold">🛰️ Live Mesh Topology</h3>
        <div className="text-xs text-muted">
          Round #{state?.gossipRound ?? 0} · {state?.totalPacketsInTransit ?? 0} packets in transit
        </div>
      </div>
      <div className="rounded-lg overflow-hidden border border-line h-[400px] bg-[#0b1020] relative">
        <ReactFlow
          nodes={displayNodes}
          edges={displayEdges}
          fitView={hasNodes}
          fitViewOptions={{ padding: 0.2 }}
          style={{ width: '100%', height: '100%', background: '#0b1020' }}
        >
          <Background color="#1d2547" gap={20} />
          <Controls className="!bg-panel !border-line" />
          <MiniMap nodeColor={n => n.style.background} maskColor="rgba(11,16,32,0.7)" />
        </ReactFlow>
        {!hasNodes && (
          <div className="absolute inset-0 flex items-center justify-center text-sm text-muted bg-[#0b1020]/80">
            No mesh devices available yet.
          </div>
        )}
        {lastAgeSec !== null && (
          <div className="absolute top-2 left-2 text-xs text-muted bg-[#071025]/70 px-2 py-1 rounded">
            Last update: {lastAgeSec}s ago
          </div>
        )}
      </div>
    </div>
  )
}

function useFlashEdges(events) {
  const [flash, setFlash] = useState(new Set())
  useEffect(() => {
    if (!events?.length) return
    const recent = events
      .filter(e => e.type === 'GOSSIP_ROUND')
      .slice(0, 1)
      .flatMap(e => e.data?.animations || [])
      .map(a => `${a.from}|${a.to}`)
    if (!recent.length) return
    setFlash(new Set(recent))
    const t = setTimeout(() => setFlash(new Set()), 1500)
    return () => clearTimeout(t)
  }, [events])
  return flash
}
