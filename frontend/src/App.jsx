// Application shell: coordinates shared data, page navigation, and feature views.
import { useEffect, useState } from 'react'
import './App.css'
import { getAttendance, getDashboardData, getServerTime, getSettings } from './api/dashboardApi'
import EmployeeManagement from './components/EmployeeManagement'
import AttendanceManagement from './components/AttendanceManagement'
import DocumentManagement from './components/DocumentManagement'
import DesignationEmployeesPage from './components/DesignationEmployeesPage'
import SbuManagement from './components/SbuManagement'
import FeedbackManagement from './components/FeedbackManagement'
import Header from './components/Header'
import ProgramsManagement from './components/ProgramsManagement'
import ProgramSettingsPage from './components/ProgramSettingsPage'
import ResourceView from './components/ResourceView'
import Sidebar from './components/Sidebar'
import StatCard from './components/StatCard'
import UsersRolesManagement from './components/UsersRolesManagement'
function MainApp() {
  const [serverTime, setServerTime] = useState(null)
  const [localDate, setLocalDate] = useState(() => new Date())
  const [activeView, setActiveView] = useState(() => {
    try {
      return window.localStorage.getItem('nalanda.activeView') || 'Dashboard'
    } catch {
      return 'Dashboard'
    }
  })
  const [dashboard, setDashboard] = useState(null)
  const [distributionProgramId, setDistributionProgramId] = useState('')
  const [distributionAttendance, setDistributionAttendance] = useState({ programId: '', items: [], error: '' })
  const [apiState, setApiState] = useState('loading')
  const [searchQuery, setSearchQuery] = useState('')
  const [programStatusFilter, setProgramStatusFilter] = useState('')
  const [sidebarPinned, setSidebarPinned] = useState(false)
  const [sidebarHovered, setSidebarHovered] = useState(false)
  const [isMobile, setIsMobile] = useState(() => window.matchMedia('(max-width: 760px)').matches)
  const [branding, setBranding] = useState({ organizationName: 'Bharat Electronics Limited (BEL)', wing: 'Quality Wing', logo: '' })
  const resourceViews = ['Programs', 'Nominations', 'Attendance', 'Faculty', 'Halls', 'Reports', 'Documents', 'Feedback', 'Users & Roles', 'Backup & Restore', 'Settings']

  function navigateTo(view) {
    setActiveView(view)
    try {
      window.localStorage.setItem('nalanda.activeView', view)
    } catch {
      // The page still navigates when browser storage is unavailable.
    }
  }

  function handleNavigate(view) {
    if (view === 'Programs') {
      setProgramStatusFilter('')
    }
    navigateTo(view)
    if (isMobile) {
      setSidebarPinned(false)
    }
  }

  function showProgramsByStatus(status) {
    setProgramStatusFilter(status)
    navigateTo('Programs')
    if (isMobile) {
      setSidebarPinned(false)
    }
  }

  useEffect(() => {
    const mediaQuery = window.matchMedia('(max-width: 760px)')
    const updateScreenSize = () => setIsMobile(mediaQuery.matches)
    mediaQuery.addEventListener('change', updateScreenSize)
    return () => mediaQuery.removeEventListener('change', updateScreenSize)
  }, [])

  useEffect(() => {
    const updateServerTime = () => {
      setLocalDate(new Date())
      getServerTime()
        .then(setServerTime)
        .catch(() => setServerTime(null))
    }
    updateServerTime()
    const intervalId = window.setInterval(updateServerTime, 60 * 1000)
    return () => window.clearInterval(intervalId)
  }, [])

  function handleSearch(query) {
    navigateTo('Employees')
    setSearchQuery(query)
    setApiState('loading')
  }

  useEffect(() => {
    getDashboardData()
      .then((data) => {
        setDashboard(data)
        setApiState('connected')
      })
      .catch(() => setApiState('offline'))
  }, [])

  useEffect(() => {
    if (!distributionProgramId) return undefined

    let active = true
    getAttendance({ programId: distributionProgramId })
      .then((data) => {
        if (active) setDistributionAttendance({ programId: distributionProgramId, items: data.items || [], error: '' })
      })
      .catch((error) => {
        if (active) setDistributionAttendance({ programId: distributionProgramId, items: [], error: error.message })
      })

    return () => { active = false }
  }, [distributionProgramId])

  useEffect(() => {
    const loadBranding = () => getSettings('general')
      .then(({ values = {} }) => setBranding((current) => ({ ...current, ...values })))
      .catch(() => {})
    loadBranding()
    const updateBranding = (event) => event.detail && setBranding((current) => ({ ...current, ...event.detail }))
    window.addEventListener('nalanda:general-settings-updated', updateBranding)
    return () => window.removeEventListener('nalanda:general-settings-updated', updateBranding)
  }, [])

  useEffect(() => {
    if (!branding.logo) return
    let favicon = document.querySelector('link[rel="icon"]')
    if (!favicon) {
      favicon = document.createElement('link')
      favicon.rel = 'icon'
      document.head.appendChild(favicon)
    }
    favicon.href = branding.logo
  }, [branding.logo])

  const summary = dashboard?.summary
  const certificationCount = typeof dashboard?.certifications === 'number' ? dashboard.certifications : null
  const hasLegacyCertifications = Array.isArray(dashboard?.certifications)
  const countDashboardPrograms = (...statuses) => {
    if (!dashboard?.programs) return '-'
    const matchingStatuses = new Set(statuses)
    return dashboard.programs.filter((program) => matchingStatuses.has(String(program.status || '').toUpperCase())).length
  }
  const liveStats = [
    { label: 'Total Programs', value: summary?.totalPrograms ?? '-', change: summary ? 'Database' : 'No data', tone: 'blue' },
    { label: 'Attendance', value: summary ? `${Number(summary.averageAttendance).toFixed(1)}%` : '-', change: summary ? 'Database' : 'No data', tone: 'green' },
    { label: 'Nominations', value: summary?.totalNominations ?? '-', change: summary ? 'Database' : 'No data', tone: 'purple' },
    { label: 'Employees', value: summary?.totalEmployees ?? '-', change: summary ? 'Database' : 'No data', tone: 'orange' },
  ]

  const liveMiniStats = [
    { label: 'Ongoing Programs', value: countDashboardPrograms('ONGOING'), tone: 'primary', status: 'ONGOING' },
    { label: 'Upcoming Programs', value: countDashboardPrograms('PLANNED', 'SCHEDULED'), tone: 'gold', status: 'UPCOMING' },
    { label: 'Completed Programs', value: countDashboardPrograms('COMPLETED'), tone: 'green', status: 'COMPLETED' },
    { label: 'Cancelled Programs', value: countDashboardPrograms('CANCELLED'), tone: 'red', status: 'CANCELLED' },
    { label: 'Active Faculty', value: dashboard?.faculty?.values?.reduce((total, value) => total + value, 0) ?? '-', tone: 'purple' },
  ]

  const programItems = dashboard?.programs?.length
    ? dashboard.programs.slice(0, 4).map((program) => ({
        name: program.name,
        meta: `${program.status} | ${program.unit}`,
      }))
    : []
  const attendeesByUnit = new Map()
  if (distributionProgramId) {
    distributionAttendance.items.forEach((record) => {
      if (String(record.status).toUpperCase() !== 'PRESENT' || !record.wing) return
      if (!attendeesByUnit.has(record.wing)) attendeesByUnit.set(record.wing, new Set())
      attendeesByUnit.get(record.wing).add(record.employeeId)
    })
  }
  const employeeDistribution = (dashboard?.employees?.labels || []).map((unit, index) => {
    if (!distributionProgramId) {
      return { unit, total: Number(dashboard?.employees?.values?.[index] || 0) }
    }

    return { unit, total: attendeesByUnit.get(unit)?.size || 0 }
  })
  const maximumUnitEmployees = Math.max(0, ...employeeDistribution.map(({ total }) => total))

  return (
    <div className="app-shell">
      {sidebarPinned && <button type="button" className="sidebar-backdrop" aria-label="Close navigation menu" onClick={() => setSidebarPinned(false)} />}
      <Sidebar activeItem={activeView} onNavigate={handleNavigate} expanded={sidebarPinned || (!isMobile && sidebarHovered)} pinned={sidebarPinned} onTogglePin={() => setSidebarPinned((open) => !open)} onMouseEnter={() => { if (!isMobile) setSidebarHovered(true) }} onMouseLeave={() => setSidebarHovered(false)} />

      <main className="main-panel">
        <Header onSearch={handleSearch} onNavigate={handleNavigate} programs={dashboard?.programs || []} organizationName={branding.organizationName} wing={branding.wing} logo={branding.logo} menuOpen={sidebarPinned} onMenuToggle={() => setSidebarPinned((open) => !open)} />

        {activeView === 'Employees' ? (
          <EmployeeManagement onApiState={setApiState} searchQuery={searchQuery} />
        ) : activeView === 'SBUs' ? (
          <SbuManagement onApiState={setApiState} />
        ) : activeView === 'Programs' ? (
          <ProgramsManagement onApiState={setApiState} initialStatus={programStatusFilter} />
        ) : activeView === 'Documents' ? (
          <DocumentManagement />
        ) : activeView === 'Feedback' ? (
          <FeedbackManagement />
        ) : activeView === 'Attendance' ? (
          <AttendanceManagement onApiState={setApiState} />
        ) : activeView === 'Settings' ? (
          <ProgramSettingsPage />
        ) : activeView === 'Users & Roles' ? (
          <UsersRolesManagement />
        ) : activeView === 'Certification' ? (
          <section className="resource-page">
            <div className="page-heading">
              <div>
                <div className="section-kicker">🏅</div>
                <h2>Certification</h2>
                <p>Certification records and management</p>
              </div>
            </div>
            <div className="panel resource-table-panel">
              <p className="empty-table">The Certification module is not available yet.</p>
            </div>
          </section>
        ) : resourceViews.includes(activeView) ? (
          <ResourceView resource={activeView} onApiState={setApiState} />
        ) : (
          <>

        <div className="welcome-row">
          <div>
            <h2>Welcome, Admin!</h2>
            <p>Here&apos;s an overview of training and program activities in the {branding.wing}.</p>
          </div>
          <div className="date-box">
            <span>{serverTime?.date || localDate.toLocaleDateString('en-IN', { day: 'numeric', month: 'long', year: 'numeric' })}</span>
            <small>{serverTime?.weekday || localDate.toLocaleDateString('en-IN', { weekday: 'long' })}</small>
          </div>
        </div>

        <section className="stats-grid">
          {liveStats.map((stat) => (
            <StatCard key={stat.label} {...stat} />
          ))}
        </section>

        <section className="mini-grid">
          {liveMiniStats.map((item) => {
            const Card = item.status ? 'button' : 'div'
            return (
              <Card
                key={item.label}
                className={`mini-card ${item.tone}${item.status ? ' mini-card-button' : ''}`}
                {...(item.status ? {
                  type: 'button',
                  'aria-label': `Show ${item.label.toLowerCase()}`,
                  onClick: () => showProgramsByStatus(item.status),
                } : {})}
              >
                <div className="mini-icon" aria-hidden="true">{item.label.charAt(0)}</div>
                <div className="mini-copy">
                  <span>{item.label}</span>
                  <strong>{item.value}</strong>
                </div>
              </Card>
            )
          })}
        </section>

        <section className="chart-grid">
          <div className="panel donut-panel">
            <div className="panel-title">
              <span className="panel-label">Program Status</span>
            </div>
            <div className="donut-wrap">
              <div className="donut-chart">
                <div className="donut-inner">
                  <strong>{summary?.totalPrograms ?? '-'}</strong>
                  <span>Programs</span>
                </div>
              </div>
              <ul className="legend">
                {(dashboard?.programsChart?.labels || []).map((label, index) => (
                  <li key={label}>
                    <button
                      type="button"
                      className="legend-filter"
                      aria-label={`Show ${label.toLowerCase()} programs`}
                      onClick={() => showProgramsByStatus(['PLANNED', 'SCHEDULED', 'UPCOMING'].includes(String(label).toUpperCase()) ? 'UPCOMING' : String(label).toUpperCase())}
                    >
                      <span className={`legend-dot ${['blue', 'teal', 'gold', 'red'][index]}`} />
                      {label}
                      <strong>{dashboard.programsChart.values[index]}</strong>
                    </button>
                  </li>
                ))}
              </ul>
            </div>
          </div>

          <div className="panel chart-panel">
            <div className="panel-title">
              <span className="panel-label">Attendance Trend (Last 6 Months)</span>
            </div>
            <div className="line-chart" aria-label="Attendance trend chart">
              <span style={{ left: '10%', bottom: '52%' }} />
              <span style={{ left: '25%', bottom: '48%' }} />
              <span style={{ left: '40%', bottom: '32%' }} />
              <span style={{ left: '55%', bottom: '20%' }} />
              <span style={{ left: '70%', bottom: '15%' }} />
              <span style={{ left: '86%', bottom: '10%' }} />
            </div>
            <div className="chart-labels">
              <span>Apr</span>
              <span>May</span>
              <span>Jun</span>
              <span>Jul</span>
              <span>Aug</span>
              <span>Sep</span>
            </div>
          </div>

          <div className="panel distribution-panel">
            <div className="panel-title">
              <span className="panel-label">{distributionProgramId ? 'Program Attendance by Unit' : 'Employee Distribution by Unit'}</span>
              <select
                className="distribution-program-select"
                aria-label="Filter employee distribution by program"
                value={distributionProgramId}
                onChange={(event) => setDistributionProgramId(event.target.value)}
              >
                <option value="">All Employees</option>
                {(dashboard?.programs || []).map((program) => (
                  <option key={program.id} value={program.id}>{program.name}</option>
                ))}
              </select>
            </div>
            {distributionProgramId && distributionAttendance.programId !== distributionProgramId
              ? <div className="empty-chart">Loading attendance data...</div>
              : distributionAttendance.error && distributionAttendance.programId === distributionProgramId
                ? <div className="empty-chart">{distributionAttendance.error}</div>
                : <div className="bar-chart">
                  {employeeDistribution.length ? employeeDistribution.map(({ unit, total }, index) => (
                    <div key={`${unit}-${index}`} className="bar-group" title={`${unit}: ${total} ${distributionProgramId ? 'employees attended' : 'employees'}`}>
                      <span
                        className={`bar ${['blue', 'green', 'gold', 'purple', 'red', 'gray'][index % 6]}`}
                        style={{ height: `${maximumUnitEmployees ? (total / maximumUnitEmployees) * 100 : 0}%` }}
                      />
                      <label>{unit}<strong>{total}</strong></label>
                    </div>
                  )) : <div className="empty-chart">No unit distribution data available.</div>}
                </div>}
          </div>
        </section>

        <section className="bottom-grid">
          <div className="panel topic-panel">
            <div className="panel-title">
              <span className="panel-label">Certification</span>
            </div>
            <div className="certification-count">
              <strong>{certificationCount ?? '-'}</strong>
              <span>
                {certificationCount === null
                  ? hasLegacyCertifications
                    ? 'Restart the backend to load this count'
                    : 'Certification count unavailable'
                  : 'people certified in completed programs'}
              </span>
            </div>
          </div>

          <div className="panel hall-panel">
            <div className="panel-title">
              <span className="panel-label">Halls Utilization</span>
            </div>
            <div className="donut-small">
              <div className="donut-center">
                <strong>{dashboard?.halls?.values?.reduce((total, value) => total + value, 0) ?? '-'}</strong>
                <span>Halls</span>
              </div>
            </div>
            <div className="legend-inline">
              {(dashboard?.halls?.labels || []).map((label, index) => (
                <div key={label} className="legend-inline-item">
                  <span className={`legend-dot ${['green', 'blue'][index]}`} />
                  <span>{label}</span>
                  <strong>{dashboard.halls.values[index]}</strong>
                </div>
              ))}
            </div>
          </div>

          <div className="panel schedule-panel">
            <div className="panel-title schedule-head">
              <span className="panel-label">Upcoming Programs</span>
              <button type="button" onClick={() => setActiveView('Programs')}>View All</button>
            </div>
            <div className="program-list">
              {programItems.map((program, index) => (
                <div key={program.name} className="program-item"><span className="program-day blue">{20 + index}</span> <div><strong>{program.name}</strong><small>{program.meta}</small></div></div>
              ))}
            </div>
          </div>
        </section>

        <section className="bottom-grid lower-grid">
          <div className="panel activity-panel">
            <div className="panel-title">
              <span className="panel-label">Recent Activities</span>
            </div>
            <div className="table-slim">
              <div className="row header">
                <span>Date</span>
                <span>Activity</span>
                <span>Details</span>
                <span>By</span>
              </div>
              <div className="row empty-table"><span>No activity data available.</span></div>
            </div>
          </div>

          <div className="panel quick-panel">
            <div className="panel-title">
              <span className="panel-label">Quick Actions</span>
            </div>
            <div className="quick-actions">
              <button type="button" onClick={() => setActiveView('Programs')}>＋ Add Program</button>
              <button type="button" onClick={() => setActiveView('Employees')}>👥 Add Employee</button>
              <button type="button" onClick={() => setActiveView('Nominations')}>📝 New Nomination</button>
              <button type="button" onClick={() => setActiveView('Reports')}>📊 Generate Report</button>
            </div>
          </div>

          <div className="panel announce-panel">
            <div className="panel-title with-link">
              <span className="panel-label">Announcements</span>
              <button type="button" onClick={() => setActiveView('Reports')}>View All</button>
            </div>
            <p className="empty-table">No announcements available.</p>
          </div>
        </section>

        <footer className="footer-bar">
          <div className="footer-brand"><span className="footer-mark">BEL</span> <span>{branding.wing} Training Management System</span></div>
          <span>Version 1.0.0 | © 2026 BEL | Internal Use Only</span>
        </footer>
          </>
        )}
      </main>
    </div>
  )
}

function App() {
  const designation = new URLSearchParams(window.location.search).get('designation')
  return designation === null
    ? <MainApp />
    : <DesignationEmployeesPage designation={designation} />
}

export default App
