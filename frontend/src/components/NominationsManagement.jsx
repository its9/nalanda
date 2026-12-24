// React UI for nominations management; owns the view interactions and calls shared API helpers as needed.
import { useEffect, useMemo, useRef, useState } from 'react'
import { getResource } from '../api/dashboardApi'

const API_BASE_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080/api'

function NominationsManagement({ data, error }) {
  const [rows, setRows] = useState(() => data?.items || [])
  const [status, setStatus] = useState('')
  const [query, setQuery] = useState('')
  const [nominationPage, setNominationPage] = useState(1)
  const [nominationPageSize, setNominationPageSize] = useState(20)
  const [eligibilityPage, setEligibilityPage] = useState(1)
  const [eligibilityPageSize, setEligibilityPageSize] = useState(20)
  const [selected, setSelected] = useState(null)
  const [eligibilityCollapsed, setEligibilityCollapsed] = useState(false)
  const [eligibilityFilter, setEligibilityFilter] = useState('ALL')
  const [program, setProgram] = useState('')
  const [programPickerSearch, setProgramPickerSearch] = useState('')
  const [programPickerOpen, setProgramPickerOpen] = useState(false)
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
  const eligibleEmployeeCount = programEmployees.filter((employee) => employee.eligible).length
  const filteredProgramEmployees = useMemo(() => programEmployees.filter((employee) => (
    eligibilityFilter === 'ALL'
    || (eligibilityFilter === 'ELIGIBLE' ? employee.eligible : !employee.eligible)
  )), [programEmployees, eligibilityFilter])
  const eligibilityPageCount = Math.max(1, Math.ceil(filteredProgramEmployees.length / eligibilityPageSize))
  const currentEligibilityPage = Math.min(eligibilityPage, eligibilityPageCount)
  const paginatedProgramEmployees = filteredProgramEmployees.slice(
    (currentEligibilityPage - 1) * eligibilityPageSize,
    currentEligibilityPage * eligibilityPageSize,
  )
  const firstEligibilityIndex = filteredProgramEmployees.length
    ? (currentEligibilityPage - 1) * eligibilityPageSize + 1
    : 0
  const lastEligibilityIndex = Math.min(currentEligibilityPage * eligibilityPageSize, filteredProgramEmployees.length)
  const eligibilityLoading = !!program && !currentEligibility
  const selectedProgram = programs.find((item) => String(item.id) === program)
  const programPickerSearchTerm = programPickerSearch.trim().toLowerCase()
  const programPickerMatches = useMemo(() => {
    const matches = programPickerSearchTerm
      ? programs.filter((item) => [
      item.name,
      item.code,
      item.batchNumber,
      `${item.name || ''} (${item.code || ''})`,
      ].some((value) => String(value || '').toLowerCase().includes(programPickerSearchTerm)))
      : programs
    return matches.slice(0, 5)
  }, [programs, programPickerSearchTerm])
  const programsById = useMemo(() => new Map(programs.map((item) => [String(item.id), item])), [programs])
  const employeesById = useMemo(() => new Map(employees.map((employee) => [
    String(employee.employeeId || employee.employeeNumber),
    employee,
  ])), [employees])
  const matchedEmployee = employeeSearch
    ? employees.find((employee) => String(employee.employeeNumber || employee.employeeId) === employeeSearch.trim())
    : null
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

    const match = employees.find((employee) => (
      String(employee.employeeNumber || employee.employeeId) === value.trim()
    ))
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
      const createdCount = result.created || 0
      const updatedCount = result.updated || 0
      const importSummary = `${createdCount} nomination${createdCount === 1 ? '' : 's'} added; ${updatedCount} nomination status${updatedCount === 1 ? '' : 'es'} updated.`
      setMessage(importSummary)
      setEligibilityRefresh((current) => current + 1)
      try {
        const refreshedNominations = await getResource('/nominations')
        setRows(refreshedNominations.items || [])
      } catch (refreshError) {
        setMessage(`${importSummary} The nomination list could not be refreshed: ${refreshError.message}`)
      }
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
  function clearProgramSelection() {
    setProgram('')
    setEligibilityFilter('ALL')
    setEligibilityRefresh((current) => current + 1)
    setSelected(null)
    setEligibilityCollapsed(false)
  }
  function selectProgram(programId) {
    setProgram(String(programId))
    setEligibilityFilter('ALL')
    setEligibilityRefresh((current) => current + 1)
    setSelected(null)
    setEligibilityCollapsed(false)
    setProgramPickerSearch('')
    setProgramPickerOpen(false)
  }
  function exportNominations() {
    if (!program) return
    const csvCell = (value) => {
      const text = String(value ?? '')
      const safeText = /^[=+\-@\t\r]/.test(text) ? `'${text}` : text
      return `"${safeText.replaceAll('"', '""')}"`
    }
    const csvRows = [
      ['Employee ID', 'Name', 'Program', 'Status', 'Email', 'Phone', 'Internal Number', 'Personal Email'],
      ...programNominations.map((row) => {
        const employee = employeesById.get(String(row.employeeNumber || row.employeeId))
        return [
          row.employeeNumber || row.employeeId,
          row.employeeName || employee?.name,
          row.programName || programsById.get(String(row.programId))?.name,
          row.status,
          employee?.belEmail || employee?.email || row.belEmail || row.email,
          employee?.phone || row.phone,
          employee?.internalPhone || employee?.internalPhoneNumber || row.internalPhone,
          employee?.personalEmail || row.personalEmail,
        ]
      }),
    ]
    const csv = `\uFEFF${csvRows.map((row) => row.map(csvCell).join(',')).join('\r\n')}`
    const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }))
    const link = document.createElement('a')
    link.href = url
    const programFileName = (selectedProgram?.name || `program-${program}`)
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, '-')
      .replace(/^-|-$/g, '')
    link.download = `nominations-${programFileName || program}.csv`
    link.click()
    window.setTimeout(() => URL.revokeObjectURL(url), 0)
  }
  const searchTerm = query.trim().toLowerCase()
  const matchingPrograms = useMemo(() => searchTerm
    ? programs.filter((item) => [
      item.name,
      item.code,
      item.batchNumber,
    ].some((value) => String(value || '').toLowerCase().includes(searchTerm)))
    : [], [programs, searchTerm])
  const programNominations = useMemo(() => {
    const scopedNominations = rows.filter((row) => (
      !program || String(row.programId) === program
    ))
    if (!program) return scopedNominations

    const latestByEmployee = new Map()
    scopedNominations.forEach((row) => {
      const employeeId = String(row.employeeNumber || row.employeeId || row.id)
      const existing = latestByEmployee.get(employeeId)
      if (!existing || Number(row.id) > Number(existing.id)) latestByEmployee.set(employeeId, row)
    })
    return [...latestByEmployee.values()].sort((first, second) => Number(first.id) - Number(second.id))
  }, [rows, program])
  const visible = useMemo(() => programNominations.filter((row) => {
    const relatedProgram = programsById.get(String(row.programId))
    const searchMatches = !searchTerm || [
      row.employeeNumber,
      row.employeeId,
      row.employeeName,
      row.programName,
      relatedProgram?.name,
      relatedProgram?.code,
    ].some((value) => String(value || '').toLowerCase().includes(searchTerm))
    return (!status || row.status === status) && searchMatches
  }), [programNominations, status, searchTerm, programsById])
  const nominationPageCount = Math.max(1, Math.ceil(visible.length / nominationPageSize))
  const currentNominationPage = Math.min(nominationPage, nominationPageCount)
  const paginatedNominations = visible.slice(
    (currentNominationPage - 1) * nominationPageSize,
    currentNominationPage * nominationPageSize,
  )
  const firstNominationIndex = visible.length ? (currentNominationPage - 1) * nominationPageSize + 1 : 0
  const lastNominationIndex = Math.min(currentNominationPage * nominationPageSize, visible.length)
  useEffect(() => {
    setNominationPage(1)
  }, [program, status, query, nominationPageSize])
  useEffect(() => {
    setEligibilityPage(1)
  }, [program, eligibilityFilter, eligibilityPageSize])
  useEffect(() => {
    if (eligibilityPage > eligibilityPageCount) setEligibilityPage(eligibilityPageCount)
  }, [eligibilityPage, eligibilityPageCount])
  useEffect(() => {
    if (nominationPage > nominationPageCount) setNominationPage(nominationPageCount)
  }, [nominationPage, nominationPageCount])
  const count = (value) => programNominations.filter((row) => row.status === value).length
  const cards = [
    ['Total Nominations', programNominations.length, 'blue'],
    ['Approved', count('APPROVED'), 'green'],
    ['Pending', count('PENDING'), 'orange'],
    ['Cancelled', count('CANCELLED'), 'red'],
  ]

  return <section className="nominations-page">
    <div className="page-heading">
      <div><div className="section-kicker">♟</div><h2>Nomination Management</h2><p>Manage nominations for training programs</p></div>
      <div className="page-actions">
        <button type="button" className="action-primary" onClick={openAddForm}>＋ Add Employee to Program</button>
        <button type="button" className="action-secondary" onClick={() => fileInput.current?.click()}>⇩ Upload Employee List (Excel)</button>
        <input ref={fileInput} hidden type="file" accept=".csv,.xlsx,.xls" onChange={importEmployeeList} />
        <button
          type="button"
          className="action-secondary"
          disabled={!program}
          title={program ? `Export nominations for ${selectedProgram?.name || 'the selected program'}` : 'Select a program to export its nominations'}
          onClick={exportNominations}
        >
          Export
        </button>
      </div>
    </div>
    {program && <div className="nomination-stat-grid">{cards.map(([label, value, tone]) => <article className={`nomination-stat ${tone}`} key={label}><span>{label}</span><strong>{value}</strong><small>For selected program</small></article>)}</div>}
    {message && <p className="form-error">{message}</p>}
    <div className="nomination-filters panel">
      <label>
        Program
        <div
          className="nomination-program-picker"
          onBlur={(event) => {
            if (!event.currentTarget.contains(event.relatedTarget)) setProgramPickerOpen(false)
          }}
        >
          <button
            type="button"
            className="nomination-program-trigger"
            aria-haspopup="listbox"
            aria-expanded={programPickerOpen}
            onClick={() => {
              const opening = !programPickerOpen
              setProgramPickerSearch('')
              setProgramPickerOpen(opening)
            }}
          >
            <span>{selectedProgram ? `${selectedProgram.name} (${selectedProgram.code})` : 'All Programs'}</span>
            <span aria-hidden="true">▾</span>
          </button>
          {programPickerOpen && <div className="nomination-program-dropdown">
            <input
              aria-label="Search programs"
              aria-controls="nomination-program-picker-suggestions"
              aria-expanded="true"
              role="combobox"
              aria-autocomplete="list"
              autoComplete="off"
              autoFocus
              placeholder="Search programs..."
              value={programPickerSearch}
              onChange={(event) => {
                if (program) clearProgramSelection()
                setProgramPickerSearch(event.target.value)
              }}
              onKeyDown={(event) => {
                if (event.key === 'Escape') setProgramPickerOpen(false)
              }}
            />
            <div id="nomination-program-picker-suggestions" className="nomination-program-suggestions" role="listbox" aria-label="Programs">
              <button type="button" role="option" aria-selected={!program} onMouseDown={(event) => event.preventDefault()} onClick={() => selectProgram('')}>
                <strong>All Programs</strong>
              </button>
              {programPickerMatches.map((item) => (
                <button type="button" role="option" aria-selected={program === String(item.id)} key={item.id} onMouseDown={(event) => event.preventDefault()} onClick={() => selectProgram(item.id)}>
                  <strong>{item.name}</strong>
                  <span>{item.code}{item.status ? ` · ${item.status}` : ''}</span>
                </button>
              ))}
              {!programPickerSearchTerm && <p>Showing up to 5 programs. Type to filter suggestions.</p>}
              {!!programPickerSearchTerm && !programPickerMatches.length && <p>No programs found.</p>}
            </div>
          </div>}
        </div>
      </label>
      <label>Nomination Status<select value={status} onChange={(event) => setStatus(event.target.value)}><option value="">All</option><option>APPROVED</option><option>PENDING</option><option>CANCELLED</option></select></label>
      <div className="nomination-search-wrap">
        <input
          aria-label="Search nominations by employee or program"
          aria-controls="nomination-program-suggestions"
          aria-expanded={matchingPrograms.length > 0}
          placeholder="Search employee ID, name, or program..."
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          onKeyDown={(event) => {
            if (event.key === 'Escape') setQuery('')
          }}
        />
        {!!matchingPrograms.length && <div id="nomination-program-suggestions" className="nomination-program-suggestions" role="listbox" aria-label="Matching programs">
          {matchingPrograms.slice(0, 10).map((item) => (
            <button type="button" role="option" aria-selected={program === String(item.id)} key={item.id} onClick={() => {
              selectProgram(item.id)
              setQuery('')
            }}>
              <strong>{item.name}</strong>
              <span>{item.code}{item.status ? ` · ${item.status}` : ''}</span>
            </button>
          ))}
        </div>}
      </div>
      <button type="button" className="filter-apply" onClick={() => setQuery((current) => current.trim())}>Apply</button>
      <button type="button" className="filter-reset" onClick={() => { setStatus(''); selectProgram(''); setQuery(''); setSelected(null); setEligibilityCollapsed(false) }}>Reset</button>
    </div>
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
          && !!programEmployees.length && <label className="eligibility-employee-filter">
            Filter by eligibility
            <select value={eligibilityFilter} onChange={(event) => setEligibilityFilter(event.target.value)}>
              <option value="ALL">All ({programEmployees.length})</option>
              <option value="ELIGIBLE">Eligible ({eligibleEmployeeCount})</option>
              <option value="NOT_ELIGIBLE">Not eligible ({programEmployees.length - eligibleEmployeeCount})</option>
            </select>
          </label>}
        {!eligibilityLoading && !employeesLoading && !currentEligibility?.error && !employeesError
          && !!programEmployees.length && !filteredProgramEmployees.length
          && <p className="nomination-warning" role="status">No employees match this eligibility filter.</p>}
        {!eligibilityLoading && !employeesLoading && !currentEligibility?.error && !employeesError
          && !!filteredProgramEmployees.length && <div>
            <div className="employee-table-wrap nomination-eligible-table-wrap">
              <table className="employee-table nomination-eligible-table">
                <thead><tr><th>#</th><th>Employee ID</th><th>Employee Name</th><th>Unit</th><th>Attendance (same program)</th><th>Eligibility</th><th>Remark</th><th>Nominate</th></tr></thead>
                <tbody>{paginatedProgramEmployees.map((employee, index) => {
                  return <tr key={employee.employeeId}>
                    <td>{(currentEligibilityPage - 1) * eligibilityPageSize + index + 1}</td>
                    <td>{employee.employeeId}</td>
                    <td>{employee.employeeName || '-'}</td>
                    <td>{employee.unit || '-'}</td>
                    <td>{employee.attendedYear ? `Attended-${employee.attendedYear}` : 'Not attended'}</td>
                    <td><span className={`employee-eligibility ${employee.eligible ? 'eligible' : 'ineligible'}`}>
                      {employee.eligible ? 'Eligible' : 'Not eligible'}
                    </span></td>
                    <td>{employee.eligibilityReason || (employee.eligible ? '' : 'Reason unavailable')}</td>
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
            </div>
            <div className="nomination-pagination">
              <span>Showing {firstEligibilityIndex}–{lastEligibilityIndex} of {filteredProgramEmployees.length}</span>
              <label>
                Rows per page
                <select
                  aria-label="Eligibility rows per page"
                  value={eligibilityPageSize}
                  onChange={(event) => setEligibilityPageSize(Number(event.target.value))}
                >
                  {[10, 20, 50, 100].map((size) => <option key={size} value={size}>{size}</option>)}
                </select>
              </label>
              <span>Page {currentEligibilityPage} of {eligibilityPageCount}</span>
              <button
                type="button"
                className="employee-page-button"
                disabled={currentEligibilityPage <= 1}
                onClick={() => setEligibilityPage((current) => Math.max(1, current - 1))}
              >
                Previous
              </button>
              <button
                type="button"
                className="employee-page-button"
                disabled={currentEligibilityPage >= eligibilityPageCount}
                onClick={() => setEligibilityPage((current) => Math.min(eligibilityPageCount, current + 1))}
              >
                Next
              </button>
            </div>
          </div>}
      </div>}
    </section>}
    {program && <div className="nomination-content-grid">
      <div className="panel nomination-list-panel">
        <div className="panel-title">
          <span className="panel-label">▣ {selectedProgram ? `Nominations — ${selectedProgram.name}` : 'Nomination List'}</span>
          <span className="result-count">Showing {firstNominationIndex}–{lastNominationIndex} of {visible.length} entries</span>
        </div>
        {error && <p className="empty-table">{error}</p>}
        {!error && <div className="employee-table-wrap">
          <table className="employee-table nomination-table">
            <thead><tr><th>#</th><th>Employee ID</th><th>Employee Name</th><th>Program</th><th>Nomination Date</th><th>Status</th><th>Actions</th></tr></thead>
            <tbody>
              {paginatedNominations.map((row, index) => (
                <tr key={row.id || index} onClick={() => { setSelected(row); setSelectedEligibleEmployee(null) }}>
                  <td>{(currentNominationPage - 1) * nominationPageSize + index + 1}</td>
                  <td>{row.employeeNumber || row.employeeId || '-'}</td>
                  <td>{row.employeeName || '-'}</td>
                  <td>{row.programName || programsById.get(String(row.programId))?.name || '-'}</td>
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
              {!visible.length && <tr><td colSpan="7" className="empty-table">
                {program
                  ? `No nominations found for ${selectedProgram?.name || 'this program'}. Use Program Eligibility to nominate an eligible employee.`
                  : 'No nominations found in the database.'}
              </td></tr>}
            </tbody>
          </table>
        </div>}
        {!error && <div className="nomination-pagination">
          <label>
            Rows per page
            <select
              aria-label="Nomination rows per page"
              value={nominationPageSize}
              onChange={(event) => setNominationPageSize(Number(event.target.value))}
            >
              {[10, 20, 50, 100].map((size) => <option key={size} value={size}>{size}</option>)}
            </select>
          </label>
          <span>Page {currentNominationPage} of {nominationPageCount}</span>
          <button
            type="button"
            className="employee-page-button"
            disabled={currentNominationPage <= 1}
            onClick={() => setNominationPage((current) => Math.max(1, current - 1))}
          >
            Previous
          </button>
          <button
            type="button"
            className="employee-page-button"
            disabled={currentNominationPage >= nominationPageCount}
            onClick={() => setNominationPage((current) => Math.min(nominationPageCount, current + 1))}
          >
            Next
          </button>
        </div>}
      </div>
      <aside className="panel nomination-details-panel">
        <div className="panel-title">
          <span className="panel-label">▣ Nomination Details</span>
          <button type="button" className="close-detail" onClick={() => setSelected(null)}>×</button>
        </div>
        {selected ? <>
          <dl className="detail-fields">
            <dt>Program</dt><dd>{selected.programName || programsById.get(String(selected.programId))?.name || selectedProgram?.name || '-'}</dd>
            <dt>Employee ID</dt><dd>{selected.employeeNumber || selected.employeeId || '-'}</dd>
            <dt>Employee Name</dt><dd>{selected.employeeName || '-'}</dd>
            <dt>Status</dt><dd><span className={`nomination-status ${String(selected.status || '').toLowerCase()}`}>{selected.status}</span></dd>
            <dt>Nomination Date</dt><dd>{selected.nominationDate || selected.createdAt || '-'}</dd>
            <dt>Remark</dt><dd>{selected.remarks || '-'}</dd>
          </dl>
          {selected.status === 'PENDING' && <div className="nomination-decision-actions">
            <button type="button" onClick={() => changeStatus(selected.id, 'APPROVED')}>Approve</button>
            <button type="button" onClick={() => changeStatus(selected.id, 'CANCELLED')}>Cancel</button>
          </div>}
        </> : <p className="empty-table">Select a nomination to view details.</p>}
      </aside>
    </div>}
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
                setEligibilityFilter('ALL')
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
            Employee ID
            <input
              required
              type="text"
              inputMode="numeric"
              pattern="[0-9]+"
              maxLength={20}
              placeholder="Enter employee ID number"
              value={employeeSearch}
              disabled={!program || eligibilityLoading || employeesLoading || !!currentEligibility?.error || !!employeesError}
              onChange={(event) => searchEmployee(event.target.value.replace(/\D/g, ''))}
              onBlur={() => {
                if (employeeSearch.trim() && !matchedEmployee) setAddError('No employee found with that ID.')
              }}
            />
          </label>
          {matchedEmployee && <p className="nomination-warning" role="status">
            Found: {matchedEmployee.employeeName || matchedEmployee.name} (ID {matchedEmployee.employeeNumber || matchedEmployee.employeeId})
          </p>}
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
