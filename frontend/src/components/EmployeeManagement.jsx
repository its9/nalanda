// React UI for employee management; owns the view interactions and calls shared API helpers as needed.
import { useEffect, useMemo, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { createEmployee, deleteEmployee, exportEmployees, getEmployee, getEmployeeNominations, getEmployeeOptions, getEmployees, getEmployeeTrainingHistory, searchEmployees, updateEmployee, uploadEmployees } from '../api/dashboardApi'
import ConfirmDialog from './ConfirmDialog'

function displayGender(gender) {
  return gender
    ? gender.toLowerCase().split('_').map((part) => part.charAt(0).toUpperCase() + part.slice(1)).join(' ')
    : '-'
}

function EmployeeManagement({ onApiState, searchQuery = '', initialEmployeeId = '' }) {
  const [employees, setEmployees] = useState([])
  const [employeeOptions, setEmployeeOptions] = useState({ units: [], sbus: {} })
  const [filters, setFilters] = useState({ sbu: '', unit: '', designation: '', gender: '', search: '' })
  const [selected, setSelected] = useState(null)
  const [designationSummaryCollapsed, setDesignationSummaryCollapsed] = useState(false)
  const [employeePage, setEmployeePage] = useState(1)
  const [employeePageSizeInput, setEmployeePageSizeInput] = useState('20')
  const [detailTab, setDetailTab] = useState('profile')
  const [trainingHistoryResult, setTrainingHistoryResult] = useState(null)
  const [trainingHistoryRefresh, setTrainingHistoryRefresh] = useState(0)
  const [nominationHistoryResult, setNominationHistoryResult] = useState(null)
  const [employeeProfileError, setEmployeeProfileError] = useState('')
  const [showForm, setShowForm] = useState(false)
  const [editingEmployee, setEditingEmployee] = useState(null)
  const [formError, setFormError] = useState('')
  const [confirmDelete, setConfirmDelete] = useState(false)
  const [importMessage, setImportMessage] = useState('')
  const [designationSourceEmployees, setDesignationSourceEmployees] = useState([])
  const [designationLoading, setDesignationLoading] = useState(true)
  const [designationError, setDesignationError] = useState('')
  const [designationRefresh, setDesignationRefresh] = useState(0)
  const importInput = useRef(null)
  const [form, setForm] = useState({ employeeId: '', name: '', sbuCode: '', unit: '', belEmail: '', personalEmail: '', phone: '', internalPhone: '', designation: '', joiningDate: '', gender: 'NOT_PREFERRED' })
  const selectedEmployeeId = selected?.employeeId
  const trainingHistoryKey = selectedEmployeeId ? `${selectedEmployeeId}:${trainingHistoryRefresh}` : ''
  const currentTrainingHistory = trainingHistoryResult?.key === trainingHistoryKey ? trainingHistoryResult : null
  const trainingHistory = currentTrainingHistory?.items || []
  const trainingHistoryError = currentTrainingHistory?.error || ''
  const trainingHistoryLoading = detailTab === 'training' && !!selectedEmployeeId && !currentTrainingHistory
  const nominationHistoryKey = trainingHistoryKey
  const currentNominationHistory = nominationHistoryResult?.key === nominationHistoryKey ? nominationHistoryResult : null
  const nominationHistory = currentNominationHistory?.items || []
  const nominationHistoryError = currentNominationHistory?.error || ''
  const nominationHistoryLoading = detailTab === 'training' && !!selectedEmployeeId && !currentNominationHistory
  const attendedPrograms = [...new Map(trainingHistory
    .filter((record) => String(record.status).toUpperCase() === 'PRESENT')
    .map((record) => [String(record.programId), record])).values()]

  useEffect(() => {
    setEmployeePage(1)
  }, [filters])

  useEffect(() => {
    const loadEmployees = searchQuery ? searchEmployees(searchQuery) : getEmployees()
    loadEmployees
      .then((response) => {
        setEmployees(response.items || [])
        onApiState('connected')
      })
      .catch(() => {
        setEmployees([])
        onApiState('offline')
      })
  }, [onApiState, searchQuery])

  useEffect(() => {
    if (!initialEmployeeId) {
      setSelected(null)
      setEmployeeProfileError('')
      return undefined
    }

    let active = true
    getEmployee(initialEmployeeId)
      .then((employee) => {
        if (!active) return
        setSelected(employee)
        setDetailTab('training')
        setEmployeeProfileError('')
      })
      .catch((error) => {
        if (active) setEmployeeProfileError(error.message)
      })

    return () => { active = false }
  }, [initialEmployeeId])

  useEffect(() => {
    getEmployeeOptions().then(setEmployeeOptions).catch(() => {})
  }, [])

  useEffect(() => {
    if (!selectedEmployeeId || detailTab !== 'training') return undefined

    let active = true
    const requestKey = `${selectedEmployeeId}:${trainingHistoryRefresh}`
    getEmployeeTrainingHistory(selectedEmployeeId)
      .then((response) => {
        if (active) {
          setTrainingHistoryResult({ key: requestKey, items: response.items || [], error: '' })
        }
      })
      .catch((error) => {
        if (active) setTrainingHistoryResult({ key: requestKey, items: [], error: error.message })
      })
    getEmployeeNominations(selectedEmployeeId)
      .then((response) => {
        if (active) setNominationHistoryResult({ key: requestKey, items: response.items || [], error: '' })
      })
      .catch((error) => {
        if (active) setNominationHistoryResult({ key: requestKey, items: [], error: error.message })
      })

    return () => { active = false }
  }, [detailTab, selectedEmployeeId, trainingHistoryRefresh])

  useEffect(() => {
    let active = true
    let latestRequest = 0
    const loadDesignationEmployees = () => {
      const requestNumber = ++latestRequest
      getEmployees()
        .then((response) => {
          if (active && requestNumber === latestRequest) {
            setDesignationSourceEmployees(response.items || [])
            setDesignationError('')
          }
        })
        .catch((error) => {
          if (active && requestNumber === latestRequest) setDesignationError(error.message)
        })
        .finally(() => {
          if (active && requestNumber === latestRequest) setDesignationLoading(false)
        })
    }

    loadDesignationEmployees()
    const intervalId = window.setInterval(loadDesignationEmployees, 15000)
    window.addEventListener('focus', loadDesignationEmployees)
    return () => {
      active = false
      window.clearInterval(intervalId)
      window.removeEventListener('focus', loadDesignationEmployees)
    }
  }, [designationRefresh])

  const designationCounts = useMemo(() => {
    const counts = new Map()
    designationSourceEmployees.forEach((employee) => {
      const designation = employee.designation?.trim().toUpperCase() || 'UNASSIGNED'
      const key = designation.toLocaleLowerCase()
      const existing = counts.get(key)
      if (existing) existing.total += 1
      else counts.set(key, { designation, total: 1 })
    })
    return [...counts.values()].sort((first, second) => first.designation.localeCompare(second.designation))
  }, [designationSourceEmployees])

  const unitDistribution = useMemo(() => {
    const counts = new Map()
    designationSourceEmployees.forEach((employee) => {
      const unit = employee.unit?.trim() || 'UNASSIGNED'
      const key = unit.toLocaleLowerCase()
      const existing = counts.get(key)
      if (existing) existing.total += 1
      else counts.set(key, { unit, total: 1 })
    })
    return [...counts.values()].sort((first, second) => first.unit.localeCompare(second.unit))
  }, [designationSourceEmployees])
  const maximumUnitEmployees = Math.max(0, ...unitDistribution.map(({ total }) => total))

  const visibleEmployees = useMemo(() => employees.filter((employee) => (
    (!filters.sbu || employee.sbu === filters.sbu) &&
    (!filters.unit || employee.unit === filters.unit) &&
    (!filters.designation || employee.designation?.trim().toUpperCase() === filters.designation) &&
    (!filters.gender || String(employee.gender || 'NOT_PREFERRED').toUpperCase() === filters.gender) &&
    (!filters.search || [
      employee.name,
      employee.employeeId,
      employee.sbu,
      employee.unit,
      employee.designation,
      employee.belEmail,
    ].some((value) => String(value || '').toLowerCase().includes(filters.search.trim().toLowerCase())))
  )), [employees, filters])
  const parsedPageSize = Number(employeePageSizeInput)
  const employeePageSize = Number.isInteger(parsedPageSize) && parsedPageSize > 0 ? parsedPageSize : 20
  const employeePageCount = Math.max(1, Math.ceil(visibleEmployees.length / employeePageSize))
  const currentEmployeePage = Math.min(employeePage, employeePageCount)
  const paginatedEmployees = visibleEmployees.slice(
    (currentEmployeePage - 1) * employeePageSize,
    currentEmployeePage * employeePageSize,
  )
  const firstVisibleEmployee = visibleEmployees.length ? (currentEmployeePage - 1) * employeePageSize + 1 : 0
  const lastVisibleEmployee = Math.min(currentEmployeePage * employeePageSize, visibleEmployees.length)

  const sbus = [...new Set(employees.map((employee) => employee.sbu).filter(Boolean))]
  const units = [...new Set(employees.map((employee) => employee.unit))]
  const filterSbus = filters.unit
    ? [...new Set(employees
      .filter((employee) => employee.unit === filters.unit)
      .map((employee) => employee.sbu)
      .filter(Boolean))]
    : []
  const designations = [...new Set(designationSourceEmployees
    .map((employee) => employee.designation?.trim().toUpperCase())
    .filter(Boolean))].sort()
  const maleCount = employees.filter((employee) => String(employee.gender).toUpperCase() === 'MALE').length
  const femaleCount = employees.filter((employee) => String(employee.gender).toUpperCase() === 'FEMALE').length
  const notPreferredCount = employees.filter((employee) => String(employee.gender).toUpperCase() === 'NOT_PREFERRED').length
  const now = new Date()
  const currentMonth = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
  const newJoineesThisMonth = employees.filter((employee) => employee.joiningDate?.slice(0, 7) === currentMonth).length
  const belEmailInvalid = form.belEmail.length > 0 && !/^[^@\s]+@bel\.co\.in$/i.test(form.belEmail.trim())
  const belEmailValue = form.belEmail.trim().toLowerCase()
  const duplicateBelEmail = belEmailValue && employees.find((employee) => (
    employee.belEmail?.trim().toLowerCase() === belEmailValue &&
    employee.employeeId !== editingEmployee?.employeeId
  ))
  const duplicateEmployee = employees.find((employee) => (
    employee.employeeId?.trim().toLowerCase() === form.employeeId.trim().toLowerCase() &&
    employee.employeeId !== editingEmployee?.employeeId
  ))

  async function submitEmployee(event) {
    event.preventDefault()
    setFormError('')
    if (duplicateEmployee) {
      setFormError(`Employee ID ${form.employeeId.trim()} already exists in the database.`)
      return
    }
    if (duplicateBelEmail) {
      setFormError(`BEL email ${form.belEmail.trim()} is already used by ${duplicateBelEmail.name} (Employee ID ${duplicateBelEmail.employeeId}).`)
      return
    }
    try {
      const employeeData = { ...form, status: editingEmployee?.status || 'ACTIVE' }
      const employee = editingEmployee
        ? await updateEmployee(editingEmployee.employeeId, employeeData)
        : await createEmployee(employeeData)
      setEmployees((current) => editingEmployee
        ? current.map((item) => item.employeeId === editingEmployee.employeeId ? employee : item)
        : [...current, employee])
      setDesignationLoading(true)
      setDesignationRefresh((current) => current + 1)
      setSelected(employee)
      setForm({ employeeId: '', name: '', sbuCode: '', unit: '', belEmail: '', personalEmail: '', phone: '', internalPhone: '', designation: '', joiningDate: '', gender: 'NOT_PREFERRED' })
      setEditingEmployee(null)
      setShowForm(false)
    } catch (error) {
      setFormError(error.message)
    }
  }

  async function handleImport(event) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    setImportMessage('Importing employees...')
    try {
      const result = await uploadEmployees(file)
      const response = await getEmployees()
      setEmployees(response.items || [])
      setDesignationLoading(true)
      setDesignationRefresh((current) => current + 1)
      setImportMessage(result.message)
      onApiState('connected')
    } catch (error) {
      setImportMessage(error.message)
    }
  }

  async function handleExport() {
    try {
      await exportEmployees()
    } catch (error) {
      setImportMessage(error.message)
    }
  }

  async function handleDelete() {
    if (!selected) return
    setConfirmDelete(true)
  }

  async function confirmEmployeeDelete() {
    try {
      await deleteEmployee(selected.employeeId)
      setEmployees((current) => current.filter((item) => item.employeeId !== selected.employeeId))
      setDesignationLoading(true)
      setDesignationRefresh((current) => current + 1)
      setSelected(null)
      setConfirmDelete(false)
    } catch (error) {
      setImportMessage(error.message)
    }
  }

  function openEditForm() {
    if (!selected) return
    setEditingEmployee(selected)
    setForm({
      employeeId: selected.employeeId || '',
      name: selected.name || '',
      sbuCode: selected.sbuCode || '',
      unit: selected.unit || '',
      belEmail: selected.belEmail || selected.email || '',
      personalEmail: selected.personalEmail || '',
      phone: selected.phone || '',
      internalPhone: selected.internalPhone || '',
      designation: selected.designation?.toUpperCase() || '',
      joiningDate: selected.joiningDate || '',
      gender: selected.gender || 'NOT_PREFERRED',
    })
    setFormError('')
    setShowForm(true)
  }

  function sbusForUnit(unitName) {
    const unit = employeeOptions.units.find((item) => item.name === unitName || item.code === unitName)
    return employeeOptions.sbus[unit?.code || unitName] || []
  }
  const availableSbus = sbusForUnit(form.unit)

  return (
    <section className="employee-page">
      <div className="page-heading">
        <div>
          <div className="section-kicker">◉</div>
          <h2>Employees Management</h2>
          <p>Manage employee profiles, SBU, training participation and more</p>
        </div>
        <div className="page-actions">
          <button type="button" className="action-primary" onClick={() => setShowForm(true)}>＋ Add Employee</button>
          <button type="button" className="action-secondary" onClick={() => importInput.current?.click()}>↥ Import CSV / Excel</button>
          <input ref={importInput} type="file" accept=".csv,.xls,.xlsx" hidden onChange={handleImport} />
          <button type="button" className="action-secondary" onClick={handleExport}>▣ Export</button>
        </div>
      </div>
      {employeeProfileError && <p className="form-error" role="alert">{employeeProfileError}</p>}

      {importMessage && <p className="form-error">{importMessage}</p>}

      {showForm && createPortal(
        <div className="employee-modal-backdrop employee-form-modal-backdrop" role="presentation">
          <form className="employee-modal employee-form-modal" onSubmit={submitEmployee} role="dialog" aria-modal="true" aria-labelledby="employee-form-title">
            <div className="panel-title">
              <span id="employee-form-title" className="panel-label">{editingEmployee ? 'Edit Employee' : 'Add Employee'}</span>
              <button type="button" className="close-detail" onClick={() => { setShowForm(false); setEditingEmployee(null) }}>×</button>
            </div>
            <label><span>Employee ID <span className="required-mark" aria-hidden="true">*</span></span><input required inputMode="numeric" pattern="[0-9]+" title="Use digits only" maxLength="20" aria-invalid={Boolean(duplicateEmployee)} aria-describedby={duplicateEmployee ? 'employee-id-warning' : undefined} value={form.employeeId} onChange={(event) => { setFormError(''); setForm({ ...form, employeeId: event.target.value.replace(/\D/g, '') }) }} />
              {duplicateEmployee && <span id="employee-id-warning" className="field-warning" role="alert">Employee ID {form.employeeId.trim()} already exists in the database.</span>}
            </label>
            <label><span>Name <span className="required-mark" aria-hidden="true">*</span></span><input required value={form.name} onChange={(event) => setForm({ ...form, name: event.target.value })} /></label>
            <div className="employee-modal-row">
              <label><span>Unit <span className="required-mark" aria-hidden="true">*</span></span><select required value={form.unit} onChange={(event) => setForm({ ...form, unit: event.target.value, sbuCode: '' })}><option value="">Select unit</option>{employeeOptions.units.map((unit) => <option key={unit.code} value={unit.name}>{unit.name}</option>)}</select></label>
            </div>
            <label>
              <span>SBU <span className="required-mark" aria-hidden="true">*</span></span>
              <select required disabled={!form.unit} value={form.sbuCode} onChange={(event) => setForm({ ...form, sbuCode: event.target.value })}>
                <option value="">{form.unit ? 'Select SBU' : 'Select a Unit first'}</option>
                {availableSbus.map((sbu) => <option key={sbu.code} value={sbu.code}>{sbu.name}</option>)}
              </select>
              {form.unit && !availableSbus.length && <span className="field-warning">No SBUs are configured for this Unit. Add one in SBU Management.</span>}
            </label>
            <label><span>BEL Email <span className="required-mark" aria-hidden="true">*</span></span>
              <input
                required
                type="email"
                pattern="[^@]+@[bB][eE][lL][.][cC][oO][.][iI][nN]"
                title="Enter a BEL email ending with @bel.co.in"
                aria-invalid={belEmailInvalid || Boolean(duplicateBelEmail)}
                aria-describedby={belEmailInvalid ? 'bel-email-warning' : duplicateBelEmail ? 'duplicate-bel-email-warning' : undefined}
                value={form.belEmail}
                onChange={(event) => { setFormError(''); setForm({ ...form, belEmail: event.target.value }) }}
              />
              {belEmailInvalid && <span id="bel-email-warning" className="field-warning" role="alert">BEL email must end with @bel.co.in.</span>}
              {duplicateBelEmail && <span id="duplicate-bel-email-warning" className="field-warning" role="alert">Email already used by {duplicateBelEmail.name} (Employee ID {duplicateBelEmail.employeeId}).</span>}
            </label>
            <label>Personal Email (optional)<input type="email" value={form.personalEmail} onChange={(event) => setForm({ ...form, personalEmail: event.target.value })} /></label>
            <div className="employee-modal-row">
              <label><span>Phone <span className="required-mark" aria-hidden="true">*</span></span><input inputMode="numeric" pattern="[0-9]*" title="Use digits only" maxLength="20" value={form.phone} onChange={(event) => setForm({ ...form, phone: event.target.value.replace(/\D/g, '') })} /></label>
              <label>Internal Phone Number<input inputMode="numeric" pattern="[0-9]*" title="Use digits only" maxLength="20" value={form.internalPhone} onChange={(event) => setForm({ ...form, internalPhone: event.target.value.replace(/\D/g, '') })} /></label>
            </div>
            <label><span>Designation <span className="required-mark" aria-hidden="true">*</span></span>
              <div className="employee-modal-row">
                <select
                  aria-label="Choose an existing designation"
                  value={designations.includes(form.designation) ? form.designation : ''}
                  onChange={(event) => setForm({ ...form, designation: event.target.value.toUpperCase() })}
                >
                  <option value="">Choose existing</option>
                  {designations.map((designation) => <option key={designation} value={designation}>{designation}</option>)}
                </select>
                <input
                  aria-label="Type a designation"
                  placeholder="Or type a designation"
                  value={form.designation}
                  onChange={(event) => setForm({ ...form, designation: event.target.value.toUpperCase() })}
                />
              </div>
            </label>
            <div className="employee-modal-row">
              <label>Joining Date<input type="date" value={form.joiningDate} onChange={(event) => setForm({ ...form, joiningDate: event.target.value })} /></label>
              <label>Gender<select required value={form.gender} onChange={(event) => setForm({ ...form, gender: event.target.value })}><option value="MALE">Male</option><option value="FEMALE">Female</option><option value="NOT_PREFERRED">Not Preferred</option></select></label>
            </div>
            {formError && <p className="form-error">{formError}</p>}
            <button type="submit" className="action-primary">{editingEmployee ? 'Update Employee' : 'Save Employee'}</button>
          </form>
        </div>,
        document.body,
      )}

      <div className="employee-stat-grid">
        <EmployeeStat label="Total Employees" value={employees.length} note="From database" tone="blue" />
        <EmployeeStat label="By SBU" value={sbus.length} note="SBUs" tone="navy" />
        <EmployeeStat label="Male Employees" value={maleCount} note="By gender" tone="green" />
        <EmployeeStat label="Female Employees" value={femaleCount} note="By gender" tone="red" />
        <EmployeeStat label="Not Preferred" value={notPreferredCount} note="By gender" tone="navy" />
        <EmployeeStat label="New Joinees (This Month)" value={newJoineesThisMonth} note="Based on joining date" tone="orange" />
      </div>

      <div className="employee-filters panel">
        <label>Unit<select value={filters.unit} onChange={(event) => setFilters({ ...filters, unit: event.target.value, sbu: '' })}><option value="">All Units</option>{units.map((item) => <option key={item}>{item}</option>)}</select></label>
        <label>SBU<select disabled={!filters.unit} value={filters.sbu} onChange={(event) => setFilters({ ...filters, sbu: event.target.value })}><option value="">{filters.unit ? 'All SBUs' : 'Select a Unit first'}</option>{filterSbus.map((item) => <option key={item}>{item}</option>)}</select></label>
        <label>Designation<select value={filters.designation} onChange={(event) => setFilters({ ...filters, designation: event.target.value })}><option value="">All Designations</option>{designations.map((item) => <option key={item} value={item}>{item}</option>)}</select></label>
        <label>Gender<select value={filters.gender} onChange={(event) => setFilters({ ...filters, gender: event.target.value })}><option value="">All Genders</option><option value="MALE">Male</option><option value="FEMALE">Female</option><option value="NOT_PREFERRED">Not Preferred</option></select></label>
        <input className="employee-search" placeholder="⌕  Search by name, employee ID, SBU..." aria-label="Search employees" value={filters.search} onChange={(event) => setFilters({ ...filters, search: event.target.value })} />
        <button type="button" className="filter-reset" onClick={() => setFilters({ sbu: '', unit: '', designation: '', gender: '', search: '' })}>Reset</button>
      </div>

      <div className="employee-content-grid employee-content-grid-empty">
        <div className="panel employee-list-panel">
          <div className="panel-title employee-list-heading">
            <span className="panel-label">▣ &nbsp; Employee List</span>
            <div className="employee-pagination">
              <span className="result-count">Showing {firstVisibleEmployee}–{lastVisibleEmployee} of {visibleEmployees.length}</span>
              <label>
                <span className="sr-only">Employees per page</span>
                <input
                  type="number"
                  min="1"
                  step="1"
                  aria-label="Employees per page"
                  value={employeePageSizeInput}
                  onChange={(event) => {
                    setEmployeePageSizeInput(event.target.value)
                    setEmployeePage(1)
                  }}
                  onBlur={() => {
                    if (!Number.isInteger(Number(employeePageSizeInput)) || Number(employeePageSizeInput) < 1) {
                      setEmployeePageSizeInput('20')
                    }
                  }}
                />
                <span className="result-count">per page</span>
              </label>
              <button type="button" className="employee-page-button" disabled={currentEmployeePage <= 1} onClick={() => setEmployeePage(currentEmployeePage - 1)}>Previous</button>
              <span className="result-count">Page {currentEmployeePage} of {employeePageCount}</span>
              <button type="button" className="employee-page-button" disabled={currentEmployeePage >= employeePageCount} onClick={() => setEmployeePage(currentEmployeePage + 1)}>Next</button>
            </div>
          </div>
          <div className="employee-table-wrap">
            <table className="employee-table">
              <thead><tr><th>Sl.No</th><th>Employee ID</th><th>Name</th><th>SBU</th><th>Unit</th><th>Designation</th><th>Gender</th><th>BEL Email</th><th>Personal Email</th><th>Phone</th><th>Internal Phone</th></tr></thead>
              <tbody>{paginatedEmployees.length ? paginatedEmployees.map((employee, index) => <tr key={employee.employeeId} onClick={() => setSelected(employee)}><td>{(currentEmployeePage - 1) * employeePageSize + index + 1}</td><td>{employee.employeeId}</td><td><span className="employee-avatar">{employee.name.charAt(0)}</span>{employee.name}</td><td>{employee.sbu || '-'}</td><td>{employee.unit}</td><td>{employee.designation || '-'}</td><td>{displayGender(employee.gender)}</td><td>{employee.belEmail || employee.email || '-'}</td><td>{employee.personalEmail || '-'}</td><td>{employee.phone || '-'}</td><td>{employee.internalPhone || '-'}</td></tr>) : <tr><td colSpan="11" className="empty-table">No employees found in the database.</td></tr>}</tbody>
            </table>
          </div>
        </div>

        {selected && !showForm && createPortal(
          <div className="employee-detail-modal-backdrop" role="presentation">
            <aside className="panel employee-detail-panel employee-detail-modal" role="dialog" aria-modal="true" aria-labelledby="employee-detail-title">
              <div className="panel-title">
                <span id="employee-detail-title" className="panel-label">♟ &nbsp; Employee Details</span>
                <button type="button" className="close-detail" aria-label="Close employee details" onClick={() => setSelected(null)}>×</button>
              </div>
              <div id="employee-detail-content">
            <div className="detail-identity"><div className="detail-avatar">{selected?.name?.charAt(0) || '-'}</div><div><h3>{selected?.name || 'No employee selected'}</h3><p>{selected?.employeeId || '-'}</p><p>{selected ? `${selected.designation || '-'} - ${selected.sbu || '-'}` : 'Select a database record'}</p><p>Gender: {displayGender(selected?.gender)}</p></div></div>
            <div className="detail-tabs">
              <button type="button" className={detailTab === 'profile' ? 'active' : ''} onClick={() => setDetailTab('profile')}>♟ Profile</button>
              <button type="button" className={detailTab === 'training' ? 'active' : ''} onClick={() => setDetailTab('training')}>▣ Training History</button>
              <button type="button">◍ Attendance</button>
            </div>
            {detailTab === 'profile' ? (
              <dl className="detail-fields">
                <DetailField label="Employee ID" value={selected?.employeeId || '-'} />
                <DetailField label="Name" value={selected?.name || '-'} />
                <DetailField label="SBU" value={selected?.sbu || '-'} />
                <DetailField label="Unit" value={selected?.unit || '-'} />
                <DetailField label="Designation" value={selected?.designation || '-'} />
                <DetailField label="Gender" value={displayGender(selected?.gender)} />
                <DetailField label="BEL Email" value={selected?.belEmail || selected?.email || '-'} />
                <DetailField label="Personal Email" value={selected?.personalEmail || '-'} />
                <DetailField label="Internal Phone" value={selected?.internalPhone || '-'} />
              </dl>
            ) : detailTab === 'training' ? (
              <div className="employee-training-history">
                <dl className="detail-fields">
                  <DetailField label="Employee ID" value={selected?.employeeId || '-'} />
                  <DetailField label="Name" value={selected?.name || '-'} />
                  <DetailField label="SBU" value={selected?.sbu || '-'} />
                  <DetailField label="Unit" value={selected?.unit || '-'} />
                  <DetailField label="Designation" value={selected?.designation || '-'} />
                  <DetailField label="Gender" value={displayGender(selected?.gender)} />
                  <DetailField label="BEL Email" value={selected?.belEmail || selected?.email || '-'} />
                  <DetailField label="Personal Email" value={selected?.personalEmail || '-'} />
                  <DetailField label="Phone" value={selected?.phone || '-'} />
                  <DetailField label="Internal Phone" value={selected?.internalPhone || '-'} />
                </dl>
                <div className="training-history-heading">
                  <strong>Programs Attended ({attendedPrograms.length})</strong>
                  <button
                    type="button"
                    className="action-secondary"
                    onClick={() => setTrainingHistoryRefresh((current) => current + 1)}
                    disabled={trainingHistoryLoading}
                  >
                    Refresh
                  </button>
                </div>
                {trainingHistoryLoading && <p className="empty-table">Loading training history...</p>}
                {trainingHistoryError && <p className="form-error" role="alert">{trainingHistoryError}</p>}
                {!trainingHistoryLoading && !trainingHistoryError && !attendedPrograms.length && (
                  <p className="empty-table">No attended programs found for this employee.</p>
                )}
                {!!attendedPrograms.length && (
                  <ul className="training-history-list">
                    {attendedPrograms.map((record) => (
                      <li key={record.id}>
                        <strong>{record.programName || 'Training Program'}</strong>
                        <span>{record.date || 'Date not recorded'}</span>
                        <span className="training-history-status">Attended</span>
                        {record.remarks && <p>{record.remarks}</p>}
                      </li>
                    ))}
                  </ul>
                )}
                <div className="training-history-heading">
                  <strong>Programs Nominated ({nominationHistory.length})</strong>
                </div>
                {nominationHistoryLoading && <p className="empty-table">Loading nomination history...</p>}
                {nominationHistoryError && <p className="form-error" role="alert">{nominationHistoryError}</p>}
                {!nominationHistoryLoading && !nominationHistoryError && !nominationHistory.length && (
                  <p className="empty-table">No nominations found for this employee.</p>
                )}
                {!!nominationHistory.length && (
                  <ul className="training-history-list">
                    {nominationHistory.map((record) => (
                      <li key={record.id}>
                        <strong>{record.programName || 'Training Program'}</strong>
                        <span>{record.nominationDate || 'Date not recorded'}</span>
                        <span className="training-history-status">{record.status || 'Status not recorded'}</span>
                        {record.remarks && <p>{record.remarks}</p>}
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            ) : null}
            <div className="employee-detail-actions"><button type="button" className="full-profile" onClick={openEditForm} disabled={!selected}>✎ Edit Employee Details</button><button type="button" className="delete-action" onClick={handleDelete} disabled={!selected}>Delete Employee</button></div>
              </div>
            </aside>
          </div>,
          document.body,
        )}
      </div>

      <div className="employee-bottom-grid">
        <div className="panel employee-chart">
          <div className="panel-title"><span className="panel-label">▣ &nbsp; Employee Distribution by Unit</span></div>
          {unitDistribution.length ? (
            <div className="bar-chart" aria-label="Employee distribution by unit">
              {unitDistribution.map(({ unit, total }, index) => (
                <div key={unit} className="bar-group" title={`${unit}: ${total} employees`}>
                  <span
                    className={`bar ${['blue', 'green', 'gold', 'purple', 'red', 'gray'][index % 6]}`}
                    style={{ height: `${maximumUnitEmployees ? (total / maximumUnitEmployees) * 100 : 0}%` }}
                  />
                  <label>{unit}<strong>{total}</strong></label>
                </div>
              ))}
            </div>
          ) : designationLoading ? <div className="empty-chart">Loading unit distribution...</div>
            : <div className="empty-chart">No unit distribution data available.</div>}
        </div>
        <div className="panel employee-chart designation-panel">
          <div className="panel-title">
            <span className="panel-label">▣ &nbsp; Employees by Designation</span>
            <button
              type="button"
              className="employee-collapse-toggle"
              aria-expanded={!designationSummaryCollapsed}
              aria-controls="employee-designation-summary"
              onClick={() => setDesignationSummaryCollapsed((collapsed) => !collapsed)}
            >
              {designationSummaryCollapsed ? 'Show' : 'Collapse'}
            </button>
          </div>
          {!designationSummaryCollapsed && <div id="employee-designation-summary">
            {designationError && <p className="form-error" role="alert">{designationError}</p>}
            {designationCounts.length ? (
              <div className="designation-content">
                <div className="designation-list" aria-label="Designation employee counts">
                  {designationCounts.map(({ designation, total }) => (
                    <a
                      key={designation}
                      href={designationTabUrl(designation)}
                      target="_blank"
                      rel="noopener noreferrer"
                    >
                      <span>{designation}</span><strong>{total}</strong>
                    </a>
                  ))}
                </div>
              </div>
            ) : designationLoading ? <div className="empty-chart">Loading designation data...</div>
              : !designationError ? <div className="empty-chart">No designation data available.</div> : null}
          </div>}
        </div>
      </div>
      {confirmDelete && <ConfirmDialog message={`Delete ${selected.name} from the database?`} onCancel={() => setConfirmDelete(false)} onConfirm={confirmEmployeeDelete} />}
    </section>
  )
}

function designationTabUrl(designation) {
  const url = new URL(window.location.href)
  url.search = ''
  url.searchParams.set('designation', designation)
  return url.toString()
}

function EmployeeStat({ label, value, note, tone, change }) {
  return <div className={`employee-stat ${tone}`}><span className="employee-stat-icon">●</span><div><span>{label}</span><strong>{value}</strong><small>{note}</small>{change && <b>{change}</b>}</div></div>
}

function DetailField({ label, value }) {
  return <><dt>{label}</dt><dd>{value}</dd></>
}

export default EmployeeManagement