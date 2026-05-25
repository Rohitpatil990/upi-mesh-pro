import React from 'react'
import { PieChart, Pie, Cell, ResponsiveContainer, BarChart, Bar, XAxis, YAxis, Tooltip, Legend } from 'recharts'

const STATUS_COLORS = {
  SETTLED: '#22c55e', DUPLICATE: '#00d4ff',
  REJECTED: '#f59e0b', INVALID: '#ef4444', RETRYING: '#7b61ff'
}

export default function AnalyticsCharts({ analytics }) {
  if (!analytics) return null
  const statusData = Object.entries(analytics.statusBreakdown || {}).map(([k, v]) => ({ name: k, value: v }))
  const fraudData  = Object.entries(analytics.fraudByType    || {}).map(([k, v]) => ({ name: k.replace(/_/g, ' '), count: v }))

  return (
    <div className="grid md:grid-cols-2 gap-4">
      <div className="card">
        <h3 className="text-base font-semibold mb-2">📊 Settlement Status Mix</h3>
        <div className="h-[260px]">
          <ResponsiveContainer>
            <PieChart>
              <Pie data={statusData} dataKey="value" nameKey="name" cx="50%" cy="50%" innerRadius={55} outerRadius={90} paddingAngle={2}>
                {statusData.map((e, i) => <Cell key={i} fill={STATUS_COLORS[e.name] || '#7b61ff'} />)}
              </Pie>
              <Tooltip contentStyle={{ background: '#141a36', border: '1px solid #232a4d', borderRadius: 8 }} />
              <Legend wrapperStyle={{ fontSize: 11 }} />
            </PieChart>
          </ResponsiveContainer>
        </div>
      </div>
      <div className="card">
        <h3 className="text-base font-semibold mb-2">🚨 Fraud Events (last hour)</h3>
        <div className="h-[260px]">
          <ResponsiveContainer>
            <BarChart data={fraudData}>
              <XAxis dataKey="name" tick={{ fontSize: 10, fill: '#8b93ad' }} interval={0} angle={-20} textAnchor="end" height={70}/>
              <YAxis tick={{ fontSize: 10, fill: '#8b93ad' }} />
              <Tooltip contentStyle={{ background: '#141a36', border: '1px solid #232a4d', borderRadius: 8 }} />
              <Bar dataKey="count" fill="#ef4444" radius={[6,6,0,0]}/>
            </BarChart>
          </ResponsiveContainer>
        </div>
      </div>
    </div>
  )
}
