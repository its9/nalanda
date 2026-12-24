// Primary application navigation and settings links.
import { useState } from 'react'
import { createPortal } from 'react-dom'

const navItems = [
  { name: 'Dashboard', icon: '⌂' },
  { name: 'Employees', icon: '👥' },
  { name: 'Programs', icon: '▣' },
  { name: 'Nominations', icon: '📝' },
  { name: 'Attendance', icon: '✓' },
  { name: 'Certification', icon: '🏅' },
  { name: 'Faculty', icon: '🎓' },
  { name: 'Halls', icon: '🏛' },
  { name: 'Reports', icon: '📊' },
  { name: 'Documents', icon: '📄' },
  { name: 'Feedback', icon: '💬' },
]

function Sidebar({ activeItem = 'Dashboard', onNavigate, expanded }) {
  const [tooltip, setTooltip] = useState(null)

  function showTooltip(event, label) {
    if (expanded) return
    const bounds = event.currentTarget.getBoundingClientRect()
    setTooltip({ label, left: bounds.right + 10, top: bounds.top + bounds.height / 2 })
  }

  function hideTooltip(event) {
    if (event.currentTarget.matches(':focus-visible') || event.currentTarget.matches(':hover')) return
    setTooltip(null)
  }

  function showKeyboardTooltip(event, label) {
    if (event.currentTarget.matches(':focus-visible')) {
      showTooltip(event, label)
    }
  }

  return (
    <>
      <aside className={`sidebar ${expanded ? 'expanded' : 'collapsed'}`} onScroll={() => setTooltip(null)}>
        <nav className="nav-list" aria-label="Sidebar navigation">
          {navItems.map((item) => (
            <button
              key={item.name}
              className={`nav-item ${item.name === activeItem ? 'active' : ''}`}
              type="button"
              aria-label={item.name}
              onMouseEnter={(event) => showTooltip(event, item.name)}
              onMouseLeave={hideTooltip}
              onFocus={(event) => showKeyboardTooltip(event, item.name)}
              onBlur={hideTooltip}
              onClick={() => onNavigate?.(item.name)}
            >
              <span className="nav-icon" aria-hidden="true">{item.icon}</span>
              {item.name}
            </button>
          ))}
        </nav>
      </aside>
      {!expanded && tooltip && createPortal(
        <span className="sidebar-tooltip" role="tooltip" style={{ left: tooltip.left, top: tooltip.top }}>
          {tooltip.label}
        </span>,
        document.body,
      )}
    </>
  )
}

export default Sidebar
