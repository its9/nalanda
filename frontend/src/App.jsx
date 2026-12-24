// Application shell: coordinates shared data, page navigation, and feature views.
import { useEffect, useState } from 'react'
import './App.css'
import { getAttendance, getCertificationDetails, getDashboardData, getServerTime, getSettings } from './api/dashboardApi'
import EmployeeManagement from './components/EmployeeManagement'
import AttendanceManagement from './components/AttendanceManagement'
import CertificationManagement from './components/CertificationManagement'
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

const PROGRAM_CHART_COLORS = ['#3aa7ff', '#2ec8bb', '#f4b037', '#f15b5b']

function getProgramStatusFilter(label) {
  const status = String(label).toUpperCase()
  return ['PLANNED', 'SCHEDULED', 'UPCOMING'].includes(status) ? 'UPCOMING' : status
}

function MainApp() {
  const [serverTime, setServerTime] = useState(null)
  const [localDate, setLocalDate] = useState(() => new Date())
  const [activeView, setActiveView] = useState(() => {
    if (new URLSearchParams(window.location.search).has('employeeId')) return 'Employees'
    try {
      return window.localStorage.getItem('nalanda.activeView') || 'Dashboard'
    } catch {
      return 'Dashboard'
    }
  })
  const [dashboard, setDashboard] = useState(null)
  const [certificationDetailsOpen, setCertificationDetailsOpen] = useState(false)
  const [certificationDetails, setCertificationDetails] = useState(null)
  const [certificationDetailsLoading, setCertificationDetailsLoading] = useState(false)
  const [certificationDetailsError, setCertificationDetailsError] = useState('')
  const [selectedCertificationProgramId, setSelectedCertificationProgramId] = useState('')
  const [distributionProgramId, setDistributionProgramId] = useState('')
  const [distributionAttendance, setDistributionAttendance] = useState({ programId: '', items: [], error: '' })
  const [apiState, setApiState] = useState('loading')
  const [searchQuery, setSearchQuery] = useState('')
  const [programStatusFilter, setProgramStatusFilter] = useState('')
  const [sidebarOpen, setSidebarOpen] = useState(false)
  const [isMobile, setIsMobile] = useState(() => window.matchMedia('(max-width: 760px)').matches)
  const [branding, setBranding] = useState({ organizationName: 'Bharat Electronics Limited (BEL)', wing: 'Quality Wing', logo: '' })
  const [employeeProfileId, setEmployeeProfileId] = useState(() => new URLSearchParams(window.location.search).get('employeeId') || '')
  const resourceViews = ['Programs', 'Nominations', 'Attendance', 'Faculty', 'Halls', 'Reports', 'Documents', 'Feedback', 'Users & Roles', 'Backup & Restore', 'Settings']

  useEffect(() => {
    if (!certificationDetailsOpen) return undefined

    function closeCertificationDialog(event) {
      if (event.key === 'Escape') setCertificationDetailsOpen(false)
    }

    window.addEventListener('keydown', closeCertificationDialog)
    return () => window.removeEventListener('keydown', closeCertificationDialog)
  }, [certificationDetailsOpen])

  function navigateTo(view) {
    if (view !== activeView) {
      window.history.pushState({ nalandaView: view }, '', window.location.href)
    }
    setActiveView(view)
    try {
      window.localStorage.setItem('nalanda.activeView', view)
    } catch {
      // The page still navigates when browser storage is unavailable.
    }
  }

  function navigateFromSettings(view) {
    if (view !== activeView) {
      window.history.pushState({ nalandaView: view, settingsParent: 'Settings' }, '', window.location.href)
    }
    setActiveView(view)
    try {
      window.localStorage.setItem('nalanda.activeView', view)
    } catch {
      // The page still navigates when browser storage is unavailable.
    }
    if (isMobile) setSidebarOpen(false)
  }

  function returnToSettings() {
    if (window.history.state?.settingsParent === 'Settings') {
      window.history.back()
      return
    }
    navigateTo('Settings')
  }

  function handleNavigate(view) {
    if (view === 'Employees' && employeeProfileId) {
      const url = new URL(window.location.href)
      url.searchParams.delete('employeeId')
      window.history.replaceState(window.history.state, '', `${url.pathname}${url.search}${url.hash}`)
      setEmployeeProfileId('')
    }
    if (view === 'Programs') {
      setProgramStatusFilter('')
    }
    navigateTo(view)
    if (isMobile) setSidebarOpen(false)
  }

  function showProgramsByStatus(status) {
    setProgramStatusFilter(status)
    navigateTo('Programs')
    if (isMobile) setSidebarOpen(false)
  }

  function openCertificationDetails(programId) {
    setCertificationDetailsOpen(true)
    if (programId != null) {
      setSelectedCertificationProgramId(String(programId))
    }
    if (certificationDetails) return
    if (certificationDetailsLoading) return

    setCertificationDetailsLoading(true)
    setCertificationDetailsError('')
    getCertificationDetails()
      .then((details) => {
        setCertificationDetails(details)
        setSelectedCertificationProgramId(String(programId ?? details.programs?.[0]?.programId ?? ''))
      })
      .catch((error) => {
        setCertificationDetailsError(error.message || 'Unable to load certification details.')
      })
      .finally(() => setCertificationDetailsLoading(false))
  }

  function handleProgramChartClick(event) {
    if (!programChartTotal) return

    let segmentIndex
    if (event.detail === 0) {
      segmentIndex = programChartValues.findIndex((value) => value > 0)
    } else {
      const bounds = event.currentTarget.getBoundingClientRect()
      const deltaX = event.clientX - (bounds.left + bounds.width / 2)
      const deltaY = event.clientY - (bounds.top + bounds.height / 2)
      const distance = Math.hypot(deltaX, deltaY)
      if (distance < bounds.width * (53 / 150) || distance > bounds.width / 2) return

      const angle = ((Math.atan2(deltaX, -deltaY) / (Math.PI * 2)) + 1) % 1
      let progress = 0
      segmentIndex = programChartValues.findIndex((value) => {
        const start = progress
        progress += value / programChartTotal
        return value > 0 && angle >= start && angle < progress
      })
    }

    const label = programChartLabels[segmentIndex]
    if (label) showProgramsByStatus(getProgramStatusFilter(label))
  }

  useEffect(() => {
    const mediaQuery = window.matchMedia('(max-width: 760px)')
    const updateScreenSize = () => {
      setIsMobile(mediaQuery.matches)
      if (!mediaQuery.matches) setSidebarOpen(false)
    }
    mediaQuery.addEventListener('change', updateScreenSize)
    return () => mediaQuery.removeEventListener('change', updateScreenSize)
  }, [])

  useEffect(() => {
    window.history.replaceState(
      { ...(window.history.state || {}), nalandaView: activeView },
      '',
      window.location.href,
    )
    const handlePopState = (event) => {
      const view = event.state?.nalandaView
      if (typeof view !== 'string') return
      setActiveView(view)
      try {
        window.localStorage.setItem('nalanda.activeView', view)
      } catch {
        // The page still navigates when browser storage is unavailable.
      }
    }
    window.addEventListener('popstate', handlePopState)
    return () => window.removeEventListener('popstate', handlePopState)
  }, [activeView])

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
    let active = true
    setCertificationDetailsLoading(true)
    getCertificationDetails()
      .then((details) => {
        if (!active) return
        setCertificationDetails(details)
        setSelectedCertificationProgramId((current) => current || String(details.programs?.[0]?.programId ?? ''))
      })
      .catch((error) => {
        if (active) setCertificationDetailsError(error.message || 'Unable to load certification details.')
      })
      .finally(() => {
        if (active) setCertificationDetailsLoading(false)
      })
    return () => {
      active = false
    }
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
  const selectedCertificationProgram = certificationDetails?.programs?.find(
    (program) => program.programId.toString() === selectedCertificationProgramId,
  )
  const programChartLabels = dashboard?.programsChart?.labels || []
  const programChartValues = programChartLabels.map((_, index) => {
    const value = Number(dashboard?.programsChart?.values?.[index] || 0)
    return Number.isFinite(value) ? Math.max(0, value) : 0
  })
  const programChartTotal = programChartValues.reduce((total, value) => total + value, 0)
  let programChartProgress = 0
  const programChartStops = programChartValues.map((value, index) => {
    const start = programChartProgress
    programChartProgress += programChartTotal ? (value / programChartTotal) * 100 : 0
    return `${PROGRAM_CHART_COLORS[index % PROGRAM_CHART_COLORS.length]} ${start}% ${programChartProgress}%`
  })
  const programChartGradient = programChartTotal
    ? `conic-gradient(${programChartStops.join(', ')})`
    : 'conic-gradient(#3aa7ff 0 25%, #2ec8bb 25% 54%, #f4b037 54% 96%, #f15b5b 96% 100%)'
  const liveStats = [
    { label: 'Total Programs', value: summary?.totalPrograms ?? '-', change: summary ? 'Database' : 'No data', tone: 'blue' },
    { label: 'Attendance', value: summary ? `${Number(summary.averageAttendance).toFixed(1)}%` : '-', change: summary ? 'Database' : 'No data', tone: 'green' },
    { label: 'Nominations', value: summary?.totalNominations ?? '-', change: summary ? 'Database' : 'No data', tone: 'purple' },
    { label: 'Employees', value: summary?.totalEmployees ?? '-', change: summary ? 'Database' : 'No data', tone: 'orange' },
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
      {isMobile && sidebarOpen && <button type="button" className="sidebar-backdrop" aria-label="Close navigation menu" onClick={() => setSidebarOpen(false)} />}
      <Sidebar activeItem={activeView} onNavigate={handleNavigate} expanded={isMobile && sidebarOpen} />

      <main className="main-panel">
        <Header onSearch={handleSearch} onNavigate={handleNavigate} programs={dashboard?.programs || []} organizationName={branding.organizationName} wing={branding.wing} logo={branding.logo} menuOpen={sidebarOpen} onMenuToggle={() => setSidebarOpen((open) => !open)} />

        {activeView === 'Employees' ? (
          <EmployeeManagement onApiState={setApiState} searchQuery={searchQuery} initialEmployeeId={employeeProfileId} />
        ) : activeView === 'SBUs' ? (
          <>
            <button type="button" className="settings-back-link" onClick={returnToSettings}>← Back to Settings</button>
            <SbuManagement onApiState={setApiState} />
          </>
        ) : activeView === 'Programs' ? (
          <ProgramsManagement onApiState={setApiState} initialStatus={programStatusFilter} />
        ) : activeView === 'Documents' ? (
          <DocumentManagement />
        ) : activeView === 'Feedback' ? (
          <FeedbackManagement />
        ) : activeView === 'Attendance' ? (
          <AttendanceManagement onApiState={setApiState} />
        ) : activeView === 'Settings' ? (
          <ProgramSettingsPage onNavigateToModule={navigateFromSettings} />
        ) : activeView === 'Users & Roles' ? (
          <>
            <button type="button" className="settings-back-link" onClick={returnToSettings}>← Back to Settings</button>
            <UsersRolesManagement />
          </>
        ) : activeView === 'Backup & Restore' ? (
          <>
            <button type="button" className="settings-back-link" onClick={returnToSettings}>← Back to Settings</button>
            <ResourceView resource={activeView} onApiState={setApiState} />
          </>
        ) : activeView === 'Certification' ? (
          <CertificationManagement onApiState={setApiState} onNavigateToPrograms={() => navigateTo('Programs')} />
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

        <section className="chart-grid">
          <div className="panel donut-panel">
            <div className="panel-title">
              <span className="panel-label">Program Status</span>
            </div>
            <div className="donut-wrap">
              <button
                type="button"
                className="donut-chart"
                style={{ background: programChartGradient }}
                aria-label="Click a chart segment to view programs with that status"
                onClick={handleProgramChartClick}
              >
                <span className="donut-inner">
                  <strong>{summary?.totalPrograms ?? '-'}</strong>
                  <span>Programs</span>
                </span>
              </button>
              <ul className="legend">
                {programChartLabels.map((label, index) => (
                  <li key={label}>
                    <button
                      type="button"
                      className="legend-filter"
                      aria-label={`Show ${label.toLowerCase()} programs`}
                      onClick={() => showProgramsByStatus(getProgramStatusFilter(label))}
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
            {certificationDetailsLoading
              ? <p className="certification-dashboard-message">Loading certification programs...</p>
              : certificationDetailsError
                ? <p className="certification-dashboard-message error">{certificationDetailsError}</p>
                : certificationDetails?.programs.length
                  ? <div className="certification-dashboard-programs">
                    {certificationDetails.programs.map((program) => (
                      <button
                        key={program.programId}
                        type="button"
                        className="certification-dashboard-program-card"
                        onClick={() => openCertificationDetails(program.programId)}
                      >
                        <span>{program.certificationName}</span>
                        <strong>{program.certifiedCount}</strong>
                      </button>
                    ))}
                  </div>
                  : <p className="certification-dashboard-message">No completed certification programs.</p>}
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

        {certificationDetailsOpen && (
          <div className="certification-dialog-backdrop" role="presentation">
            <section className="certification-dialog" role="dialog" aria-modal="true" aria-labelledby="certification-dialog-title">
              <header className="certification-dialog-header">
                <div>
                  <h2 id="certification-dialog-title">Certification details</h2>
                  <p>{selectedCertificationProgram?.certificationName || 'Certified employees'}</p>
                </div>
                <button type="button" className="certification-dialog-close" onClick={() => setCertificationDetailsOpen(false)} aria-label="Close certification details">×</button>
              </header>

              {certificationDetailsLoading && <p className="certification-dialog-message" role="status">Loading certification details...</p>}
              {certificationDetailsError && <p className="certification-dialog-message error" role="alert">{certificationDetailsError}</p>}

              {certificationDetails && !certificationDetailsLoading && selectedCertificationProgram && (
                <div className="employee-table-wrap certification-employee-table-wrap">
                  <table className="employee-table certification-employee-table">
                    <thead>
                      <tr>
                        <th>Employee ID</th>
                        <th>Employee name</th>
                        <th>Designation</th>
                        <th>BEL email</th>
                        <th>Phone</th>
                        <th>SBU</th>
                        <th>Unit</th>
                        <th>Joining date</th>
                        <th>Last certified</th>
                        <th>Years certified</th>
                      </tr>
                    </thead>
                    <tbody>
                      {selectedCertificationProgram.employees.map((employee) => (
                        <tr key={employee.employeeId}>
                          <td>{employee.employeeId}</td>
                          <td>{employee.employeeName || employee.employeeId}</td>
                          <td>{employee.designation || '—'}</td>
                          <td>{employee.belEmail || '—'}</td>
                          <td>{employee.phone || '—'}</td>
                          <td>{employee.sbu || '—'}</td>
                          <td>{employee.unit || '—'}</td>
                          <td>{employee.joiningDate || '—'}</td>
                          <td>{employee.lastCertifiedDate || '—'}</td>
                          <td>{employee.yearsCertified?.length ? employee.yearsCertified.join(', ') : '—'}</td>
                        </tr>
                      ))}
                      {!selectedCertificationProgram.employees.length && (
                        <tr><td colSpan="10">No certified employees are recorded for this program.</td></tr>
                      )}
                    </tbody>
                  </table>
                </div>
              )}
              {certificationDetails && !certificationDetailsLoading && !selectedCertificationProgram && (
                <p className="certification-dialog-message">No certification details found for this program.</p>
              )}
            </section>
          </div>
        )}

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
