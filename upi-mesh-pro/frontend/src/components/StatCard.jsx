import React from 'react'

export default function StatCard({ icon, label, value, sub, color = 'accent' }) {
  const colorMap = {
    accent:  'from-accent to-accent2',
    success: 'from-success to-[#15803d]',
    warning: 'from-warning to-[#b45309]',
    danger:  'from-danger to-[#991b1b]'
  }
  return (
    <div className="card card-hover animate-fade-in">
      <div className="flex items-center justify-between mb-3">
        <div className="label">{label}</div>
        <div className={`w-9 h-9 rounded-lg bg-gradient-to-br ${colorMap[color]} flex items-center justify-center text-white text-base shadow-glow`}>
          {icon}
        </div>
      </div>
      <div className="stat-num">{value}</div>
      {sub && <div className="text-xs text-muted mt-1">{sub}</div>}
    </div>
  )
}
