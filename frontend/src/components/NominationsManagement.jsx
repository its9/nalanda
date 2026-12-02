// React UI for nominations management; owns the view interactions and calls shared API helpers as needed.
import { useEffect, useMemo, useRef, useState } from 'react'
import { getResource } from '../api/dashboardApi'

const API_BASE_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080/api'

function NominationsManagement({ data, error }) {
  const [rows, setRows] = useState(() => data?.items || [])
  const [status, setStatus] = useState('')
  const [query, setQuery] = useState('')
  const [selected, setSelected] = useState(null)
  const [eligibilityCollapsed, setEligibilityCollapsed] = useState(false)
  const [program, setProgram] = useState('')
  const [programs, setPrograms] = useState([])
  const [message, setMessage] = useState('')
  const [employees, setEmployees] = useState([])
  const [employeesLoading, setEmployeesLoading] = useState(true)
  const [employeesError, setEmployeesError] = useState('')
  const [showAdd, setShowAdd] = useState(false)
  const [employeeId, setEmployeeId] = useState('')
  const [employeeSearch, setEmployeeSearch] = useState('')
  const [eligibilityResult, setEligibilityResult] = useState(null)
  const [eligibilityRefresh, setEligibilityRefresh] = useState(0)
  const [addError, setAddError] = useState('')
  const [checkingAttendance, setCheckingAttendance] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const fileInput = useRef(null)
  const attendanceCheckRef = useRef(0)
  const eligibilityKey = program ? `${program}:${eligibilityRefresh}` : ''
  const currentEligibility = eligibilityResult?.key === eligibilityKey ? eligibilityResult : null
  const eligibleEmployees = currentEligibility
    ? employees.filter((employee) => currentEligibility.employeeIds.has(String(employee.employeeId || employee.employeeNumber)))
    : []
  const programEmployees = currentEligibility?.employees || []
  const eligibilityLoading = !!program && !currentEligibility
  const selectedProgram = programs.find((item) => String(item.id) === program)
  useEffect(() => {
    getResource('/programs').then((response) => setPrograms(response.items || [])).catch(() => setPrograms([]))
    getResource('/employees')
      .then((response) => setEmployees(response.items || []))
      .catch((requestError) => setEmployeesError(requestError.message))
      .finally(() => setEmployeesLoading(false))
  }, [])
  useEffect(() => {
    if (!program) return undefined

    let active = true
    const requestKey = `${program}:${eligibilityRefresh}`
    const query = new URLSearchParams({ programId: program })
    fetch(`${API_BASE_URL}/nominations/eligible-employees?${query}`)
      .then(async (response) => {
        const result = await response.json().catch(() => ({}))
        if (!response.ok) throw new Error(result.message || 'Unable to load eligible employees.')
        return result
      })
      .then((result) => {
        if (active) {
          setEligibilityResult({
            key: requestKey,
            employeeIds: new Set((result.employeeIds || []).map(String)),
            employees: result.employees || [],
            error: '',
          })
        }
      })
      .catch((requestError) => {
        if (active) {
          setEligibilityResult({
            key: requestKey,
            employeeIds: new Set(),
            employees: [],
            error: requestError.message,
          })
        }
      })

    return () => { active = false }
  }, [program, eligibilityRefresh])

  async function changeStatus(id, nextStatus) {
    const response = await fetch(`${API_BASE_URL}/nominations/${id}/${nextStatus === 'APPROVED' ? 'approve' : 'cancel'}`, { method: 'PUT' })
    const result = await response.json().catch(() => ({}))
    if (!response.ok) {
      setMessage(result.message || 'Unable to update nomination status.')
      return
    }
    setRows((current) => current.map((row) => row.id === id ? { ...row, status: nextStatus } : row))
    setSelected((current) => current?.id === id ? { ...current, status: nextStatus } : current)
    setMessage(`Nomination ${nextStatus.toLowerCase()}.`)
    if (nextStatus === 'CANCELLED') setEligibilityRefresh((current) => current + 1)
  }
  async function addEmployee(employeeIdToAdd = employeeId) {
    const targetEmployeeId = String(employeeIdToAdd || '')
    if (!program || !targetEmployeeId) {
      setMessage('Select a program and employee first.')
      return
    }
    if (!currentEligibility?.employeeIds.has(targetEmployeeId)) {
      const errorMessage = 'This employee is not eligible for this program.'
      setAddError(errorMessage)
      setMessage(errorMessage)
      return
    }
    setSubmitting(true)
    setAddError('')
    try {
      const response = await fetch(`${API_BASE_URL}/nominations`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ programId: Number(program), employeeId: targetEmployeeId, status: 'PENDING' }),
      })
      const result = await response.json().catch(() => ({}))
      if (!response.ok) {
        throw new Error(result.message || 'Unable to add employee.')
      }
      setRows((current) => [...current, result])
      setSelected(result)
      setAddError('')
      setMessage('Employee added to the program.')
      setShowAdd(false)
      setEmployeeId('')
      setEmployeeSearch('')
      setEligibilityRefresh((current) => current + 1)
    } catch (requestError) {
      const errorMessage = requestError instanceof Error ? requestError.message : 'Unable to add employee.'
      setAddError(errorMessage)
      setMessage(errorMessage)
    } finally {
      setSubmitting(false)
    }
  }
  async function searchEmployee(value) {
    setEmployeeSearch(value)
    setEmployeeId('')
    setAddError('')
    const checkId = ++attendanceCheckRef.current
    setCheckingAttendance(false)
    if (!program || !currentEligibility || !value) return

    const match = employees.find((employee) => {
      const id = String(employee.employeeNumber || employee.employeeId)
      const name = employee.employeeName || employee.name || ''
      return value === id || value === `${id} - ${name}`
    })
    if (!match) return

    const id = String(match.employeeNumber || match.employeeId)
    setEmployeeId(id)
    if (currentEligibility.employeeIds.has(id)) return

    setCheckingAttendance(true)
    try {
      const params = new URLSearchParams({ programId: program, employeeId: id })
      const response = await fetch(`${API_BASE_URL}/nominations/history/previous-attendance?${params}`)
      const result = await response.json().catch(() => ({}))
      if (!response.ok) throw new Error(result.message || 'Unable to check employee attendance.')
      if (checkId !== attendanceCheckRef.current) return
      setAddError(result.alreadyAttendedPreviousYear
        ? result.message
        : 'This employee is not eligible for this program based on its designation, dates, or an existing nomination.')
    } catch (requestError) {
      if (checkId === attendanceCheckRef.current) {
        setAddError(requestError instanceof Error ? requestError.message : 'Unable to check employee attendance.')
      }
    } finally {
      if (checkId === attendanceCheckRef.current) setCheckingAttendance(false)
    }
  }
  async function importEmployeeList(event) {
    const file = event.target.files?.[0]
    if (!file) return
    if (!program) {
      setMessage('Select a program before uploading the employee list.')
      event.target.value = ''
      return
    }

    const body = new FormData()
    body.append('file', file)
    body.append('programId', program)
    try {
      const response = await fetch(`${API_BASE_URL}/nominations/import`, { method: 'POST', body })
      const result = await response.json().catch(() => ({}))
      if (!response.ok) throw new Error(result.message || 'Unable to import employee nominations.')
      setMessage(`${result.created || 0} employee nominations imported.`)
      setEligibilityRefresh((current) => current + 1)
    } catch (requestError) {
      setMessage(requestError instanceof Error ? requestError.message : 'Unable to import employee nominations.')
    } finally {
      event.target.value = ''
    }
  }
  function openAddForm() {
    attendanceCheckRef.current += 1
    setCheckingAttendance(false)
    setAddError('')
    setEmployeeId('')
    setEmployeeSearch('')
    setEligibilityRefresh((current) => current + 1)
    setShowAdd(true)
  }
  const visible = useMemo(() => rows.filter((row) =>
    (!status || row.status === status) &&
    (!program || String(row.programId) === program) &&
    (!query || JSON.stringify(row).toLowerCase().includes(query.toLowerCase()))), [rows, status, program, query])
  const count = (value) => rows.filter((row) => row.status === value).length
  const cards = [['Total Nominations', rows.length, 'blue'], ['Approved', count('APPROVED'), 'green'], ['Pending', count('PENDING'), 'orange'], ['Cancelled', count('CANCELLED'), 'red']]

  return <section className="nominations-page">
    <div className="page-heading">
      <div><div className="section-kicker">♟</div><h2>Nomination Management</h2><p>Manage nominations for training programs</p></div>
      <div className="page-actions">
        <button type="button" className="action-primary" onClick={openAddForm}>＋ Add Employee to Program</button>
        <button type="button" className="action-secondary" onClick={() => fileInput.current?.click()}>⇩ Upload Employee List (Excel)</button>
        <input ref={fileInput} hidden type="file" accept=".csv,.xlsx,.xls" onChange={importEmployeeList} />
        <button type="button" className="action-secondary">Export</button>
      </div>
    </div>
    <div className="nomination-stat-grid">{cards.map(([label, value, tone]) => <article className={`nomination-stat ${tone}`} key={label}><span>{label}</span><strong>{value}</strong><small>From database</small></article>)}</div>
    {message && <p className="form-error">{message}</p>}<div className="nomination-filters panel"><label>Program<select value={program} onChange={(event) => { setProgram(event.target.value); setEligibilityRefresh((current) => current + 1); setSelected(null); setEligibilityCollapsed(false) }}><option value="">All Programs</option>{programs.map((item) => <option key={item.id} value={item.id}>{item.name} ({item.code})</option>)}</select></label><label>Nomination Status<select value={status} onChange={(event) => setStatus(event.target.value)}><option value="">All</option><option>APPROVED</option><option>PENDING</option><option>CANCELLED</option></select></label><input placeholder="Search by employee name or ID..." value={query} onChange={(event) => setQuery(event.target.value)} /><button type="button" className="filter-apply">Apply</button><button type="button" className="filter-reset" onClick={() => { setStatus(''); setProgram(''); setQuery(''); setSelected(null); setEligibilityCollapsed(false) }}>Reset</button></div>
    {program && <section className="panel nomination-eligible-panel" aria-live="polite">
      <div className="panel-title">
        <span className="panel-label">Program Eligibility{selectedProgram ? ` — ${selectedProgram.name}` : ''}</span>
        <div className="eligibility-panel-actions">
          {!eligibilityLoading && !employeesLoading && !currentEligibility?.error && !employeesError
            && <span className="result-count">{currentEligibility.employeeIds.size} eligible / {programEmployees.length} employees</span>}
          <button
            type="button"
            className="eligibility-toggle"
            aria-expanded={!eligibilityCollapsed}
            aria-controls="program-eligibility-content"
            onClick={() => setEligibilityCollapsed((collapsed) => !collapsed)}
          >
            {eligibilityCollapsed ? 'Open' : 'Close'}
          </button>
        </div>
      </div>
      {!eligibilityCollapsed && <div id="program-eligibility-content">
        {(eligibilityLoading || employeesLoading)
          && <p className="nomination-warning" role="status">Loading eligible employees…</p>}
        {currentEligibility?.error && <p className="form-error" role="alert">{currentEligibility.error}</p>}
        {employeesError && <p className="form-error" role="alert">Unable to load employee details: {employeesError}</p>}
        {!eligibilityLoading && !employeesLoading && !currentEligibility?.error && !employeesError
          && !programEmployees.length && <p className="nomination-warning" role="status">No employees found for this program.</p>}
        {!eligibilityLoading && !employeesLoading && !currentEligibility?.error && !employeesError
          && !!programEmployees.length && <div className="employee-table-wrap nomination-eligible-table-wrap">
            <table className="employee-table nomination-eligible-table">
              <thead><tr><th>#</th><th>Employee ID</th><th>Employee Name</th><th>Unit</th><th>Attendance (same program)</th><th>Eligibility</th><th>Nominate</th></tr></thead>
              <tbody>{programEmployees.map((employee, index) => {
                return <tr key={employee.employeeId}>
                  <td>{index + 1}</td>
                  <td>{employee.employeeId}</td>
                  <td>{employee.employeeName || '-'}</td>
                  <td>{employee.unit || '-'}</td>
                  <td>{employee.attendedYear ? `Attended-${employee.attendedYear}` : 'Not attended'}</td>
                  <td><span className={`employee-eligibility ${employee.eligible ? 'eligible' : 'ineligible'}`}>
                    {employee.eligible ? 'Eligible' : 'Not eligible'}
                  </span></td>
                  <td>
                    {employee.eligible && <button
                      type="button"
                      className="eligible-nomination-button"
                      aria-label={`Nominate ${employee.employeeName || employee.employeeId} for ${selectedProgram?.name || 'this program'}`}
                      disabled={submitting}
                      onClick={() => addEmployee(employee.employeeId)}
                    >
                      {submitting ? 'Adding...' : 'Nominate'}
                    </button>}
                  </td>
                </tr>
              })}</tbody>
            </table>
          </div>}
      </div>}
    </section>}
    <div className="nomination-content-grid">
      <div className="panel nomination-list-panel">
        <div className="panel-title">
          <span className="panel-label">▣ Nomination List</span>
          <span className="result-count">Showing {visible.length} of {rows.length} entries</span>
        </div>
        {error && <p className="empty-table">{error}</p>}
        {!error && <div className="employee-table-wrap">
          <table className="employee-table nomination-table">
            <thead><tr><th>#</th><th>Employee ID</th><th>Employee Name</th><th>Nomination Date</th><th>Status</th><th>Actions</th></tr></thead>
            <tbody>
              {visible.map((row, index) => (
                <tr key={row.id || index} onClick={() => { setSelected(row); setSelectedEligibleEmployee(null) }}>
                  <td>{index + 1}</td>
                  <td>{row.employeeNumber || row.employeeId || '-'}</td>
                  <td>{row.employeeName || '-'}</td>
                  <td>{row.nominationDate || row.createdAt || '-'}</td>
                  <td><span className={`nomination-status ${String(row.status || '').toLowerCase()}`}>{row.status || '-'}</span></td>
                  <td>{row.status === 'PENDING'
                    ? <span className="nomination-row-actions">
                      <button type="button" onClick={(event) => { event.stopPropagation(); changeStatus(row.id, 'APPROVED') }}>Approve</button>
                      <button type="button" onClick={(event) => { event.stopPropagation(); changeStatus(row.id, 'CANCELLED') }}>Cancel</button>
                    </span>
                    : '-'}</td>
                </tr>
              ))}
              {!visible.length && <tr><td colSpan="6" className="empty-table">No nominations found in the database.</td></tr>}
            </tbody>
          </table>
        </div>}
      </div>
      <aside className="panel nomination-details-panel">
        <div className="panel-title">
          <span className="panel-label">▣ Nomination Details</span>
          <button type="button" className="close-detail" onClick={() => setSelected(null)}>×</button>
        </div>
        {selected ? <>
          <dl className="detail-fields">
            <dt>Program</dt><dd>{selected.programName || selectedProgram?.name || '-'}</dd>
            <dt>Employee ID</dt><dd>{selected.employeeNumber || selected.employeeId || '-'}</dd>
            <dt>Employee Name</dt><dd>{selected.employeeName || '-'}</dd>
            <dt>Status</dt><dd><span className={`nomination-status ${String(selected.status || '').toLowerCase()}`}>{selected.status}</span></dd>
            <dt>Nomination Date</dt><dd>{selected.nominationDate || selected.createdAt || '-'}</dd>
          </dl>
          {selected.status === 'PENDING' && <div className="nomination-decision-actions">
            <button type="button" onClick={() => changeStatus(selected.id, 'APPROVED')}>Approve</button>
            <button type="button" onClick={() => changeStatus(selected.id, 'CANCELLED')}>Cancel</button>
          </div>}
        </> : <p className="empty-table">Select a nomination to view details.</p>}
      </aside>
    </div>
    {showAdd && (
      <div className="employee-modal-backdrop">
        <form className="employee-modal" onSubmit={(event) => { event.preventDefault(); addEmployee() }}>
          <div className="panel-title">
            <span className="panel-label">Add Employee to Program</span>
            <button type="button" className="close-detail" onClick={() => { attendanceCheckRef.current += 1; setCheckingAttendance(false); setShowAdd(false) }}>×</button>
          </div>
          <label>
            Program
            <select
              required
              value={program}
              onChange={(event) => {
                attendanceCheckRef.current += 1
                setCheckingAttendance(false)
                setProgram(event.target.value)
                setEligibilityRefresh((current) => current + 1)
                setEmployeeId('')
                setEmployeeSearch('')
                setAddError('')
              }}
            >
              <option value="">Select program</option>
              {programs.map((item) => <option key={item.id} value={item.id}>{item.name} ({item.startDate || '-'} to {item.endDate || '-'})</option>)}
            </select>
          </label>
          {eligibilityLoading && <p className="nomination-warning" role="status">Checking employee training history...</p>}
          {currentEligibility?.error && <p className="form-error" role="alert">{currentEligibility.error}</p>}
          {employeesError && <p className="form-error" role="alert">Unable to load employee details: {employeesError}</p>}
          {program && currentEligibility && !currentEligibility.error && !eligibleEmployees.length && (
            <p className="nomination-warning" role="status">No eligible employees remain for this program.</p>
          )}
          {!program && <p className="nomination-warning" role="status">Select a program to see eligible employees.</p>}
          <label>
            Search Employee
            <input
              required
              list="eligible-employee-options"
              placeholder="Search by employee ID or name; only eligible employees can be added"
              value={employeeSearch}
              disabled={!program || eligibilityLoading || employeesLoading || !!currentEligibility?.error || !!employeesError}
              onChange={(event) => searchEmployee(event.target.value)}
            />
            <datalist id="eligible-employee-options">
              {employees.map((item) => (
                <option key={item.employeeId || item.employeeNumber}
                  value={`${item.employeeNumber || item.employeeId} - ${item.employeeName || item.name}`}
                />
              ))}
            </datalist>
          </label>
          {checkingAttendance && <p className="nomination-warning" role="status">Checking this employee’s attendance history...</p>}
          {addError && <p className="form-error" role="alert">{addError}</p>}
          <button
            type="submit"
            className="action-primary"
            disabled={submitting || checkingAttendance || eligibilityLoading || employeesLoading || !!currentEligibility?.error || !!employeesError || !employeeId || !currentEligibility?.employeeIds.has(String(employeeId))}
          >
            {submitting ? 'Adding...' : 'Add Employee'}
          </button>
        </form>
      </div>
    )}
  </section>
}

export default NominationsManagement
