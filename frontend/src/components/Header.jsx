// Shared header for organization branding, search, notifications, and mobile navigation.
import { useEffect, useRef, useState } from 'react'

function Header({ onSearch, onNavigate, programs = [], organizationName = 'Bharat Electronics Limited (BEL)', wing = 'Quality Wing', logo = '', menuOpen = false, onMenuToggle }) {
  const [query, setQuery] = useState('')
  const [notificationsOpen, setNotificationsOpen] = useState(false)
  const [adminMenuOpen, setAdminMenuOpen] = useState(false)
  const adminMenuRef = useRef(null)

  useEffect(() => {
    if (!adminMenuOpen) return undefined

    function closeOnOutsideClick(event) {
      if (!adminMenuRef.current?.contains(event.target)) {
        setAdminMenuOpen(false)
      }
    }

    function closeOnEscape(event) {
      if (event.key === 'Escape') {
        setAdminMenuOpen(false)
      }
    }

    document.addEventListener('pointerdown', closeOnOutsideClick)
    document.addEventListener('keydown', closeOnEscape)
    return () => {
      document.removeEventListener('pointerdown', closeOnOutsideClick)
      document.removeEventListener('keydown', closeOnEscape)
    }
  }, [adminMenuOpen])

  function submitSearch(event) {
    event.preventDefault()
    if (query.trim()) onSearch(query.trim())
  }

  const upcomingPrograms = programs
    .filter((program) => program.startDate && new Date(`${program.startDate}T00:00:00`) >= new Date())
    .sort((left, right) => new Date(left.startDate) - new Date(right.startDate))
    .slice(0, 4)

  return (
    <header className="topbar">
      <button
        type="button"
        className="menu-toggle mobile-menu-toggle"
        onClick={onMenuToggle}
        aria-label={menuOpen ? 'Close navigation menu' : 'Open navigation menu'}
        aria-expanded={menuOpen}
      >
        ☰
      </button>
      <div className="brand-header">
        <div className="header-badge">{logo ? <img src={logo} alt="" /> : 'BEL'}</div>
        <div>
          <h1>{organizationName}</h1>
          <p>{wing} | Training &amp; Program Management System</p>
        </div>
      </div>

      <div className="topbar-actions">
        <form className="search-box" onSubmit={submitSearch}>
          <span>⌕</span>
          <input value={query} onChange={(event) => setQuery(event.target.value)} type="search" placeholder="Search programs, employees, halls..." aria-label="Search" />
        </form>
        <button type="button" className="notification-btn" onClick={() => setNotificationsOpen((open) => !open)} aria-label="Notifications">◔</button>
        {notificationsOpen && <div className="notification-popover"><strong>Upcoming Programs</strong>{upcomingPrograms.length ? upcomingPrograms.map((program) => <div className="notification-item" key={program.id || program.code}><b>{program.name}</b><small>{program.startDate} · {program.status}</small></div>) : <span>No upcoming programs</span>}</div>}
        <div className="admin-menu" ref={adminMenuRef}>
          <button
            type="button"
            className="user-pill admin-menu-trigger"
            aria-haspopup="menu"
            aria-expanded={adminMenuOpen}
            onClick={() => setAdminMenuOpen((open) => !open)}
          >
            <span className="user-avatar">A</span>
            <span>Admin</span>
            <small>{wing}</small>
            <span className="admin-menu-chevron" aria-hidden="true">▾</span>
          </button>
          {adminMenuOpen && (
            <div className="admin-menu-popover" role="menu">
              <button
                type="button"
                className="admin-menu-item"
                role="menuitem"
                onClick={() => {
                  setAdminMenuOpen(false)
                  onNavigate?.('Settings')
                }}
              >
                <span aria-hidden="true">⚙</span>
                Settings
              </button>
              <button
                type="button"
                className="admin-menu-item"
                role="menuitem"
              >
                <span aria-hidden="true">↪</span>
                Logout
              </button>
            </div>
          )}
        </div>
      </div>
    </header>
  )
}

export default Header
