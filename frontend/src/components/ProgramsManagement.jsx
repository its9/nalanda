// React UI for programs management; owns the view interactions and calls shared API helpers as needed.
import { useEffect, useMemo, useRef, useState } from 'react'
import { getResource, getTrainingMaster, importPrograms } from '../api/dashboardApi'
import ConfirmDialog from './ConfirmDialog'

const API_BASE_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080/api'
const emptyForm = { batchNumber: '', code: '', name: '', coordinator: '', unit: '', hall: '', type: '', status: 'PLANNED', startDate: '', endDate: '', programDays: '', hoursPerDay: 8, eligibleDesignations: [], trainingId: '' }

function countProgramDays(startDate, endDate) {
  if (!startDate || !endDate) return 0
  const currentDate = new Date(`${startDate}T00:00:00`)
  const lastDate = new Date(`${endDate}T00:00:00`)
  let days = 0
  while (currentDate <= lastDate) {
    if (currentDate.getDay() !== 0) days += 1
    currentDate.setDate(currentDate.getDate() + 1)
  }
  return days
}

function exportFilteredPrograms(programs) {
  const headers = ['batchNumber', 'code', 'name', 'coordinator', 'unit', 'hall', 'type', 'status', 'startDate', 'endDate', 'hoursPerDay']
  const rows = programs.map((program) => [
    program.batchNumber,
    program.code,
    program.name,
    program.coordinator,
    program.unit,
    program.hall,
    program.type,
    program.status,
    program.startDate,
    program.endDate,
    Number(program.hoursPerDay) >= 1 ? program.hoursPerDay : 8,
  ])
  const escapeCsv = (value) => {
    const text = value == null ? '' : String(value)
    return /[",\r\n]/.test(text) ? `"${text.replaceAll('"', '""')}"` : text
  }
  const content = [headers, ...rows].map((row) => row.map(escapeCsv).join(',')).join('\r\n')
  const url = URL.createObjectURL(new Blob([content], { type: 'text/csv;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = 'programs.csv'
  link.click()
  URL.revokeObjectURL(url)
}

async function saveProgram(method, id, form) {
  const response = await fetch(`${API_BASE_URL}/programs${id ? `/${id}` : ''}`, { method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ ...form, trainingId: form.trainingId === '' ? null : Number(form.trainingId), programDays: form.programDays === '' ? null : Number(form.programDays), hoursPerDay: Number(form.hoursPerDay) }) })
  const body = await response.text()
  let data = {}
  try { data = body ? JSON.parse(body) : {} } catch { /* The server may return plain text for an error. */ }
  if (!response.ok) throw new Error(data.message || body || `Program request failed: ${response.status}`)
  return data
}

function ProgramsManagement({ onApiState, initialStatus = '' }) {
  const [programs, setPrograms] = useState([])
  const [halls, setHalls] = useState([])
  const [programTypes, setProgramTypes] = useState([])
  const [programTypesLoading, setProgramTypesLoading] = useState(true)
  const [programTypesError, setProgramTypesError] = useState('')
  const [trainingMaster, setTrainingMaster] = useState([])
  const [trainingMasterLoading, setTrainingMasterLoading] = useState(true)
  const [trainingMasterError, setTrainingMasterError] = useState('')
  const [designations, setDesignations] = useState([])
  const [designationOptionsLoading, setDesignationOptionsLoading] = useState(true)
  const [designationOptionsError, setDesignationOptionsError] = useState('')
  const [selected, setSelected] = useState(null)
  const [filters, setFilters] = useState({ hall: '', type: '', status: initialStatus })
  const [programSearch, setProgramSearch] = useState('')
  const [programPage, setProgramPage] = useState(1)
  const [programPageSizeInput, setProgramPageSizeInput] = useState('20')
  const [showForm, setShowForm] = useState(false)
  const [editing, setEditing] = useState(null)
  const [form, setForm] = useState(emptyForm)
  const [error, setError] = useState('')
  const [importMessage, setImportMessage] = useState('')
  const importInput = useRef(null)
  const [confirmDelete, setConfirmDelete] = useState(false)

  function loadPrograms() {
    getResource('/programs').then((response) => {
      setPrograms(response.items || [])
      setProgramPage(1)
      onApiState('connected')
    }).catch(() => onApiState('offline'))
  }

  function updateFilters(nextFilters) {
    setFilters(nextFilters)
    setProgramPage(1)
  }

  useEffect(() => {
    loadPrograms()
    getResource('/halls').then((response) => setHalls(response.items || [])).catch(() => setHalls([]))
    getResource('/programs/types')
      .then((types) => setProgramTypes(Array.isArray(types) ? types : []))
      .catch((requestError) => setProgramTypesError(requestError.message))
      .finally(() => setProgramTypesLoading(false))
    getTrainingMaster()
      .then((response) => setTrainingMaster(response.items || []))
      .catch((requestError) => setTrainingMasterError(requestError.message))
      .finally(() => setTrainingMasterLoading(false))
    getResource('/employees').then((response) => {
      const options = [...new Set((response.items || [])
        .map((employee) => String(employee.designation || '').trim().toUpperCase())
        .filter(Boolean))]
      setDesignations(options.sort((left, right) => left.localeCompare(right)))
    }).catch((requestError) => setDesignationOptionsError(requestError.message))
      .finally(() => setDesignationOptionsLoading(false))
  }, [])

  const statusClass = (status) => `program-status ${String(status || '').toLowerCase()}`
  const searchTerm = programSearch.trim().toLowerCase()
  const visiblePrograms = useMemo(() => programs.filter((program) => {
    const status = String(program.status || '').toUpperCase()
    const statusMatches = !filters.status
      || (filters.status === 'UPCOMING' ? ['PLANNED', 'SCHEDULED'].includes(status) : status === filters.status)
    return (!filters.hall || program.hall === filters.hall)
      && (!filters.type || program.type === filters.type)
      && statusMatches
      && (!searchTerm || [
        program.name,
        program.code,
        program.batchNumber,
        program.type,
        program.hall,
      ].some((value) => String(value || '').toLowerCase().includes(searchTerm)))
  }), [programs, filters, searchTerm])
  const parsedPageSize = Number(programPageSizeInput)
  const programPageSize = Number.isInteger(parsedPageSize) && parsedPageSize > 0 ? parsedPageSize : 20
  const programPageCount = Math.max(1, Math.ceil(visiblePrograms.length / programPageSize))
  const currentProgramPage = Math.min(programPage, programPageCount)
  const paginatedPrograms = visiblePrograms.slice(
    (currentProgramPage - 1) * programPageSize,
    currentProgramPage * programPageSize,
  )
  const firstVisibleProgram = visiblePrograms.length ? (currentProgramPage - 1) * programPageSize + 1 : 0
  const lastVisibleProgram = Math.min(currentProgramPage * programPageSize, visiblePrograms.length)
  const counts = { total: programs.length, ongoing: programs.filter((item) => item.status === 'ONGOING').length, upcoming: programs.filter((item) => ['PLANNED', 'SCHEDULED'].includes(item.status)).length, completed: programs.filter((item) => item.status === 'COMPLETED').length, cancelled: programs.filter((item) => item.status === 'CANCELLED').length }

  function openCreate() { setEditing(null); setForm({ ...emptyForm, type: programTypes[0] || '' }); setError(''); setShowForm(true) }
  function openEdit() { if (!selected) return; setEditing(selected); setForm({ ...emptyForm, ...selected }); setError(''); setShowForm(true) }
  async function submit(event) { event.preventDefault(); setError(''); try { const saved = await saveProgram(editing ? 'PUT' : 'POST', editing?.id, form); setPrograms((current) => editing ? current.map((item) => item.id === saved.id ? saved : item) : [...current, saved]); setSelected(saved); setShowForm(false) } catch (requestError) { setError(requestError.message) } }
  async function deleteProgram() { if (selected) setConfirmDelete(true) }
  async function confirmProgramDelete() { const response = await fetch(`${API_BASE_URL}/programs/${selected.id}`, { method: 'DELETE' }); if (!response.ok) { setError('Unable to delete this program.'); return } setPrograms((current) => current.filter((item) => item.id !== selected.id)); setSelected(null); setConfirmDelete(false) }
  async function handleImport(event) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    setImportMessage('Importing programs...')
    try {
      const result = await importPrograms(file)
      const response = await getResource('/programs')
      setPrograms(response.items || [])
      setProgramPage(1)
      setImportMessage(result.message)
      onApiState('connected')
    } catch (requestError) {
      setImportMessage(requestError.message)
    }
  }

  async function handleExport() {
    setImportMessage('')
    try {
      exportFilteredPrograms(visiblePrograms)
      setImportMessage(`${visiblePrograms.length} filtered programs exported successfully.`)
    } catch (requestError) {
      setImportMessage(requestError.message)
    }
  }

  return <section className="programs-page">
    <div className="page-heading"><div><div className="section-kicker">▣</div><h2>Programs Management</h2><p>Create, manage and track training programs</p></div><div className="page-actions"><button type="button" className="action-primary" onClick={openCreate}>＋ Add Program</button><button type="button" className="action-secondary" onClick={() => importInput.current?.click()}>↥ Import (Excel)</button><input ref={importInput} type="file" accept=".csv,.xlsx,.xls" hidden onChange={handleImport} /><button type="button" className="action-secondary" onClick={handleExport}>▣ Export</button></div></div>
    {importMessage && <p className="import-feedback" role="status">{importMessage}</p>}
    <div className="program-stat-grid"><ProgramStat label="Total Programs" value={counts.total} tone="blue" /><ProgramStat label="Ongoing Programs" value={counts.ongoing} tone="green" /><ProgramStat label="Upcoming Programs" value={counts.upcoming} tone="orange" /><ProgramStat label="Completed Programs" value={counts.completed} tone="teal" /><ProgramStat label="Cancelled Programs" value={counts.cancelled} tone="red" /></div>
    <div className="program-filters panel">
      <label>Hall<select value={filters.hall} onChange={(event) => updateFilters({ ...filters, hall: event.target.value })}><option value="">All Halls</option>{[...new Set(programs.map((item) => item.hall).filter(Boolean))].map((item) => <option key={item}>{item}</option>)}</select></label>
      <label>Program Type<select value={filters.type} onChange={(event) => updateFilters({ ...filters, type: event.target.value })}><option value="">All Types</option>{programTypes.map((type) => <option key={type}>{type}</option>)}</select></label>
      <label>Status<select value={filters.status} onChange={(event) => updateFilters({ ...filters, status: event.target.value })}><option value="">All Status</option><option value="UPCOMING">UPCOMING</option>{['PLANNED', 'SCHEDULED', 'ONGOING', 'COMPLETED', 'CANCELLED'].map((item) => <option key={item}>{item}</option>)}</select></label>
      <label className="program-search-label">Search<input type="search" placeholder="Name, code, batch, type, or hall" value={programSearch} onChange={(event) => { setProgramSearch(event.target.value); setProgramPage(1) }} /></label>
      <button type="button" className="filter-apply" onClick={loadPrograms}>Apply</button>
      <button type="button" className="filter-reset" onClick={() => { updateFilters({ hall: '', type: '', status: '' }); setProgramSearch('') }}>Reset</button>
    </div>
    <div className="program-content-grid">
      <div className="panel program-list-panel">
        <div className="panel-title employee-list-heading">
          <span className="panel-label">▣ &nbsp; Program List</span>
          <div className="employee-pagination">
            <span className="result-count">Showing {firstVisibleProgram}–{lastVisibleProgram} of {visiblePrograms.length}</span>
            <label>
              <span className="sr-only">Programs per page</span>
              <input
                type="number"
                min="1"
                step="1"
                aria-label="Programs per page"
                value={programPageSizeInput}
                onChange={(event) => {
                  setProgramPageSizeInput(event.target.value)
                  setProgramPage(1)
                }}
                onBlur={() => {
                  if (!Number.isInteger(Number(programPageSizeInput)) || Number(programPageSizeInput) < 1) {
                    setProgramPageSizeInput('20')
                  }
                }}
              />
              <span className="result-count">per page</span>
            </label>
            <button type="button" className="employee-page-button" disabled={currentProgramPage <= 1} onClick={() => setProgramPage(currentProgramPage - 1)}>Previous</button>
            <span className="result-count">Page {currentProgramPage} of {programPageCount}</span>
            <button type="button" className="employee-page-button" disabled={currentProgramPage >= programPageCount} onClick={() => setProgramPage(currentProgramPage + 1)}>Next</button>
          </div>
        </div>
        <div className="employee-table-wrap">
          <table className="employee-table program-table">
            <thead><tr><th>#</th><th>Program ID</th><th>Program Name</th><th>Type</th><th>Hall</th><th>Status</th><th>Days</th></tr></thead>
            <tbody>{paginatedPrograms.length ? paginatedPrograms.map((program, index) => <tr key={program.id} onClick={() => setSelected(program)}><td>{(currentProgramPage - 1) * programPageSize + index + 1}</td><td>{program.code}</td><td>{program.name}</td><td>{program.type}</td><td>{program.hall || '-'}</td><td><span className={statusClass(program.status)}>{program.status}</span></td><td>{program.programDays || '-'}</td></tr>) : <tr><td colSpan="7" className="empty-table">No programs found in the database.</td></tr>}</tbody>
          </table>
        </div>
      </div>
      <aside className="panel program-detail-panel"><div className="panel-title"><span className="panel-label">▣ &nbsp; Program Details</span><button type="button" className="close-detail" onClick={() => setSelected(null)}>×</button></div>{selected ? <><div className="program-detail-hero">{selected.name}</div><dl className="detail-fields"><dt>Program ID</dt><dd>{selected.code}</dd><dt>Program Name</dt><dd>{selected.name}</dd><dt>Program Type</dt><dd>{selected.type}</dd><dt>Hall</dt><dd>{selected.hall || '-'}</dd><dt>Status</dt><dd><span className={statusClass(selected.status)}>{selected.status}</span></dd><dt>Start Date</dt><dd>{selected.startDate || '-'}</dd><dt>End Date</dt><dd>{selected.endDate || '-'}</dd><dt>Duration</dt><dd>{selected.programDays || '-'} Days</dd><dt>Hours / Day</dt><dd>{selected.hoursPerDay || '-'}</dd><dt>Eligible Designations</dt><dd>{selected.eligibleDesignations?.length ? selected.eligibleDesignations.join(', ') : 'All levels'}</dd></dl><div className="program-detail-actions"><button type="button" onClick={openEdit}>✎ Edit</button><button type="button" className="delete-action" onClick={deleteProgram}>Delete</button></div></> : <p className="empty-table">Select a program to view details.</p>}</aside>
    </div>
    {showForm && <ProgramForm form={form} setForm={setForm} halls={halls} programs={programs} programTypes={programTypes} programTypesLoading={programTypesLoading} programTypesError={programTypesError} trainingMaster={trainingMaster} trainingMasterLoading={trainingMasterLoading} trainingMasterError={trainingMasterError} designations={designations} designationOptionsLoading={designationOptionsLoading} designationOptionsError={designationOptionsError} editing={editing} error={error} onClose={() => setShowForm(false)} onSubmit={submit} />}
    {confirmDelete && <ConfirmDialog message={`Delete program "${selected.name}"?`} onCancel={() => setConfirmDelete(false)} onConfirm={confirmProgramDelete} />}
  </section>
}

function ProgramForm({ form, setForm, halls, programs, programTypes, programTypesLoading, programTypesError, trainingMaster, trainingMasterLoading, trainingMasterError, designations, designationOptionsLoading, designationOptionsError, editing, error, onClose, onSubmit }) {
  const fields = [['name', 'Program Name'], ['code', 'Program Code'], ['batchNumber', 'Batch Number']]
  const scheduled = !['PLANNED', 'CANCELLED'].includes(form.status)
  const [programDaysEdited, setProgramDaysEdited] = useState(() => (
    scheduled
    && Number(form.programDays) > 0
    && Number(form.programDays) !== countProgramDays(form.startDate, form.endDate)
  ))
  const selectedHall = halls.find((hall) => hall.name === form.hall)
  const designationOptions = [...new Set([...designations, ...(form.eligibleDesignations || [])])]
    .sort((left, right) => left.localeCompare(right))
  const trainingOptions = trainingMaster.filter((training) => training.active
    || String(training.id) === String(form.trainingId))
  const dateAwareStatus = (hall) => {
    if (!hall || !scheduled) return ''
    if (!form.startDate || !form.endDate) return 'SELECT DATES'
    const overlaps = (program) => program.id !== editing?.id && program.hall === hall.name
      && ['SCHEDULED', 'ONGOING'].includes(program.status)
      && program.startDate && program.endDate
      && program.startDate <= form.endDate && program.endDate >= form.startDate
    return programs.some(overlaps) ? 'BOOKED' : 'AVAILABLE'
  }
  const calculatedDays = countProgramDays(form.startDate, form.endDate)
  const programDays = scheduled
    ? (programDaysEdited ? form.programDays : calculatedDays || '')
    : form.programDays || ''
  function updateScheduleDate(field, value) {
    setProgramDaysEdited(false)
    setForm((current) => ({ ...current, [field]: value, programDays: '' }))
  }
  return (
    <div className="employee-modal-backdrop employee-form-modal-backdrop program-form-modal-backdrop" role="presentation">
      <form className="employee-modal program-modal" onSubmit={onSubmit} role="dialog" aria-modal="true" aria-labelledby="program-form-title">
        <div className="panel-title">
          <span className="panel-label" id="program-form-title">{editing ? 'Edit Program' : 'Add Program'}</span>
          <button type="button" className="close-detail" onClick={onClose} aria-label="Close program form">×</button>
        </div>
        <label>
          <span>Training Name <span className="required-mark" aria-hidden="true">*</span></span>
          <select required value={form.trainingId || ''} onChange={(event) => setForm({ ...form, trainingId: event.target.value })}>
            <option value="">Select Training</option>
            {trainingOptions.map((training) => <option key={training.id} value={training.id}>{training.name} ({training.code})</option>)}
          </select>
          {trainingMasterLoading && <small>Loading training master...</small>}
          {trainingMasterError && <small className="form-error">Unable to load training master: {trainingMasterError}</small>}
          {!trainingMasterLoading && !trainingMasterError && trainingOptions.length === 0 && <small className="form-error">No active trainings are available. Add one in Training Master settings first.</small>}
        </label>
        {fields.map(([key, label]) => (
          <label key={key}>
            <span>{label} <span className="required-mark" aria-hidden="true">*</span></span>
            <input required value={form[key] || ''} onChange={(event) => setForm({ ...form, [key]: event.target.value })} />
          </label>
        ))}
        <label>
          <span>Type <span className="required-mark" aria-hidden="true">*</span></span>
          <select required value={form.type} onChange={(event) => setForm({ ...form, type: event.target.value })}>
            <option value="">Select Program Type</option>
            {programTypes.map((type) => <option key={type}>{type}</option>)}
          </select>
          {programTypesLoading && <small>Loading program types...</small>}
          {programTypesError && <small className="form-error">Unable to load program types: {programTypesError}</small>}
          {!programTypesLoading && !programTypesError && programTypes.length === 0 && <small className="form-error">No program types are configured in the database.</small>}
        </label>
        <label>
          <span>Status <span className="required-mark" aria-hidden="true">*</span></span>
          <select required value={form.status} onChange={(event) => {
            const status = event.target.value
            setProgramDaysEdited(false)
            setForm({ ...form, status, ...(status === 'PLANNED' || status === 'CANCELLED' ? { startDate: '', endDate: '' } : {}) })
          }}>
            {['PLANNED', 'SCHEDULED', 'ONGOING', 'COMPLETED', 'CANCELLED'].map((item) => <option key={item}>{item}</option>)}
          </select>
        </label>
        {scheduled && (
          <div className="program-form-row">
            <label>
              <span>Start Date <span className="required-mark" aria-hidden="true">*</span></span>
              <input required type="date" value={form.startDate || ''} onChange={(event) => updateScheduleDate('startDate', event.target.value)} />
            </label>
            <label>
              <span>End Date <span className="required-mark" aria-hidden="true">*</span></span>
              <input required type="date" min={form.startDate || undefined} value={form.endDate || ''} onChange={(event) => updateScheduleDate('endDate', event.target.value)} />
            </label>
          </div>
        )}
        <label>
          Hall
          <select value={form.hall || ''} onChange={(event) => setForm({ ...form, hall: event.target.value })}>
            <option value="">Select Hall</option>
            {halls.map((hall) => {
              const availability = dateAwareStatus(hall)
              const availabilityLabel = availability ? ` - ${availability}` : ''
              return <option key={hall.id} value={hall.name} disabled={scheduled && form.startDate && form.endDate && availability !== 'AVAILABLE' && hall.name !== form.hall}>{hall.name} ({hall.capacity}){availabilityLabel}</option>
            })}
          </select>
          {selectedHall && scheduled && <small className={`program-hall-status ${dateAwareStatus(selectedHall) === 'AVAILABLE' ? 'available' : 'unavailable'}`}>Selected hall: {selectedHall.name} — {dateAwareStatus(selectedHall)}</small>}
        </label>
        {scheduled && <small className="program-hall-help">Select dates to check hall availability for that date range.</small>}
        <fieldset className="program-eligibility-field">
          <legend>Eligible Designations / Levels</legend>
          <p>Select one or more employee designations. Leave all unchecked to allow every level.</p>
          {designationOptionsLoading && <small>Loading employee designations…</small>}
          {designationOptionsError && <small className="form-error">Unable to load employee designations: {designationOptionsError}</small>}
          {!designationOptionsLoading && !designationOptionsError && designationOptions.length === 0 && <small>No employee designations are available.</small>}
          <div className="program-eligibility-options">
            {designationOptions.map((designation) => (
              <label key={designation}>
                <input
                  type="checkbox"
                  checked={(form.eligibleDesignations || []).includes(designation)}
                  onChange={(event) => {
                    const current = form.eligibleDesignations || []
                    const eligibleDesignations = event.target.checked
                      ? [...current, designation]
                      : current.filter((value) => value !== designation)
                    setForm({ ...form, eligibleDesignations })
                  }}
                />
                {designation}
              </label>
            ))}
          </div>
        </fieldset>
        <div className="program-form-row">
          <label>
            <span>Program Days <span className="required-mark" aria-hidden="true">*</span></span>
            <input required min="1" type="number" value={programDays} placeholder={scheduled ? 'Calculated from dates' : 'Enter program days'} onChange={(event) => {
              setProgramDaysEdited(true)
              setForm({ ...form, programDays: event.target.value })
            }} />
            {scheduled && <small className="program-hall-help">Calculated from the date range, excluding Sundays. Edit for other holidays.</small>}
          </label>
          <label>
            <span>Hours / Day <span className="required-mark" aria-hidden="true">*</span></span>
            <input required type="number" min="1" value={form.hoursPerDay || ''} onChange={(event) => setForm({ ...form, hoursPerDay: event.target.value })} />
          </label>
        </div>
        {error && <p className="form-error">{error}</p>}
        <button type="submit" className="action-primary" disabled={programTypesLoading || Boolean(programTypesError) || programTypes.length === 0 || trainingMasterLoading || Boolean(trainingMasterError) || trainingOptions.length === 0}>{editing ? 'Update Program' : 'Save Program'}</button>
      </form>
    </div>
  )
}

function ProgramStat({ label, value, tone }) { return <div className={`employee-stat ${tone}`}><span className="employee-stat-icon">●</span><div><span>{label}</span><strong>{value}</strong><small>From database</small></div></div> }

export default ProgramsManagement