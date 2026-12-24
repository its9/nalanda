// React UI for program settings page; owns the view interactions and calls shared API helpers as needed.
import { useEffect, useMemo, useRef, useState } from 'react'
import {
  createTrainingMaster,
  createUnit,
  deleteTrainingMaster,
  deleteUnit,
  getSettings,
  getTrainingMaster,
  getUnits,
  updateSettings,
  updateTrainingMaster,
  updateUnit,
} from '../api/dashboardApi'
import ConfirmDialog from './ConfirmDialog'

const initialRules = {
  requireNominationApproval: true,
  limitParticipants: true,
  allowWaitlist: false,
  allowExternalParticipants: false,
  autoCloseNominations: true,
  minimumParticipants: 5,
  maximumParticipants: 100,
}

const initialDefaults = {
  durationDays: 1,
  startTime: '09:00',
  endTime: '17:00',
  hall: '',
}

const initialCodeFormat = {
  prefix: 'TRG',
  year: new Date().getFullYear(),
  sequenceLength: 3,
}

const initialProgramTypes = [
  { id: 1, name: 'Workshop', description: 'Hands-on training' },
  { id: 2, name: 'Seminar', description: 'Knowledge sharing session' },
  { id: 3, name: 'Training', description: 'Regular training program' },
  { id: 4, name: 'Awareness', description: 'Awareness programs' },
  { id: 5, name: 'Certification', description: 'Certification program' },
  { id: 6, name: 'Orientation', description: 'New joiner orientation' },
]

const initialStatuses = ['Planned', 'Upcoming', 'Ongoing', 'Completed', 'Cancelled', 'Postponed']
const standardRepeatIntervals = [1, 2, 3, 5, 10]
const API_BASE_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080/api'
const settingsCards = [
  { title: 'General', icon: '⚙', description: 'Manage general application settings.' },
  { title: 'Program Settings', icon: '▣', description: 'Configure program type options and defaults.' },
  { title: 'Units', icon: '◈', description: 'Manage organizational units.' },
  { title: 'Training Master', icon: '📚', description: 'Manage reusable training courses and the program type assigned to each course.' },
  { title: 'Nomination Settings', icon: '📝', description: 'Configure nomination rules and approvals.' },
  { title: 'Attendance Settings', icon: '✓', description: 'Configure attendance rules.' },
  { title: 'Hall Settings', icon: '🏛', description: 'Configure halls and availability.' },
  { title: 'Approval Workflow', icon: '⇢', description: 'Configure approval steps.' },
  { title: 'Notifications', icon: '🔔', description: 'Configure email and in-app notifications.' },
  { title: 'SBU Management', icon: '◈', description: 'Manage strategic business units.', view: 'SBUs' },
  { title: 'Users & Roles', icon: '👤', description: 'Manage user access and permissions.', view: 'Users & Roles' },
  { title: 'Backup & Restore', icon: '💾', description: 'Create or restore system backups.', view: 'Backup & Restore' },
]

function download(path, filename) {
  const link = document.createElement('a')
  link.href = `${API_BASE_URL}${path}`
  link.download = filename
  link.click()
}

function parseCsv(content) {
  const text = content.replace(/^\uFEFF/, '').replace(/\r\n?/g, '\n')
  const rows = []
  let row = []
  let value = ''
  let quoted = false

  for (let index = 0; index < text.length; index += 1) {
    const character = text[index]
    if (quoted) {
      if (character === '"' && text[index + 1] === '"') {
        value += '"'
        index += 1
      } else if (character === '"') {
        quoted = false
      } else {
        value += character
      }
    } else if (character === '"' && value === '') {
      quoted = true
    } else if (character === ',') {
      row.push(value)
      value = ''
    } else if (character === '\n') {
      row.push(value)
      if (row.some((cell) => cell.trim())) rows.push(row)
      row = []
      value = ''
    } else {
      value += character
    }
  }

  if (quoted) throw new Error('The CSV file contains an unclosed quoted field.')
  if (value || row.length) {
    row.push(value)
    if (row.some((cell) => cell.trim())) rows.push(row)
  }
  return rows
}

function exportTrainingMaster(trainings, filename = 'training-master.csv') {
  const headers = ['Training Code', 'Training Name', 'Program Type', 'Description', 'Repeat After (Years)', 'Active']
  const csvCell = (value) => {
    const text = String(value ?? '')
    const safeText = /^[=+\-@\t\r]/.test(text) ? `'${text}` : text
    return `"${safeText.replaceAll('"', '""')}"`
  }
  const rows = trainings.map((training) => [
    training.code,
    training.name,
    training.programType,
    training.description,
    training.repeatAfterYears,
    training.active ? 'TRUE' : 'FALSE',
  ])
  const content = `\uFEFF${[headers, ...rows].map((row) => row.map(csvCell).join(',')).join('\r\n')}`
  const url = URL.createObjectURL(new Blob([content], { type: 'text/csv;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 0)
}

function ProgramSettingsPage({ onNavigateToModule }) {
  const [activeTab, setActiveTab] = useState(null)
  const [programTypes, setProgramTypes] = useState([])
  const [rules, setRules] = useState(initialRules)
  const [defaults, setDefaults] = useState(initialDefaults)
  const [codeFormat, setCodeFormat] = useState(initialCodeFormat)
  const [statuses, setStatuses] = useState(initialStatuses)
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState('')
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [masterDataForm, setMasterDataForm] = useState(null)
  const [masterDataFormError, setMasterDataFormError] = useState('')
  const [deleteTarget, setDeleteTarget] = useState(null)

  function openSettingsCard(tab) {
    window.history.pushState(
      { ...(window.history.state || {}), settingsTab: tab },
      '',
      window.location.href,
    )
    setActiveTab(tab)
  }

  function returnToSettingsCards() {
    if (window.history.state?.settingsTab) {
      window.history.back()
      return
    }
    setActiveTab(null)
  }

  useEffect(() => {
    const handlePopState = (event) => {
      setActiveTab(typeof event.state?.settingsTab === 'string' ? event.state.settingsTab : null)
    }
    window.addEventListener('popstate', handlePopState)
    return () => window.removeEventListener('popstate', handlePopState)
  }, [])

  useEffect(() => {
    getSettings('program')
      .then(({ values = {} }) => {
        const configuredTypes = Array.isArray(values.programTypes) && values.programTypes.length
          ? values.programTypes
          : Array.isArray(values.types) && values.types.length
            ? values.types
            : initialProgramTypes
        setProgramTypes(configuredTypes.map((item, index) => ({
          id: item.id ?? index + 1,
          name: String(item.name ?? item.type ?? '').trim(),
          description: item.description || '',
        })).filter((item) => item.name))
        setRules({ ...initialRules, ...(values.rules || {}) })
        const storedDefaults = { ...initialDefaults, ...(values.defaults || {}) }
        delete storedDefaults.type
        delete storedDefaults.category
        setDefaults(storedDefaults)
        const storedCodeFormat = { ...initialCodeFormat, ...(values.codeFormat || {}) }
        delete storedCodeFormat.categoryCode
        setCodeFormat(storedCodeFormat)
        const storedStatuses = Array.isArray(values.statuses) ? values.statuses : []
        setStatuses([...new Set([...initialStatuses, ...storedStatuses])])
      })
      .catch((requestError) => setError(requestError.message))
      .finally(() => setLoading(false))
  }, [])

  const save = async (section, values) => {
    setSaving(section)
    setMessage('')
    setError('')
    try {
      await updateSettings('program', values)
      setMessage(`${section} saved successfully.`)
    } catch (requestError) {
      setError(requestError.message)
    } finally {
      setSaving('')
    }
  }

  const persist = (changes, section) => save(section, {
    programTypes, rules, defaults, codeFormat, statuses, ...changes,
  })

  const addProgramStatus = () => {
    const status = window.prompt('New program status')
    const normalizedStatus = status?.trim()
    if (!normalizedStatus || statuses.some((item) => item.toLowerCase() === normalizedStatus.toLowerCase())) return
    const nextStatuses = [...statuses, normalizedStatus]
    setStatuses(nextStatuses)
    persist({ statuses: nextStatuses }, 'Program statuses')
  }

  const openMasterDataForm = (row = null) => {
    setMasterDataForm({
      id: row?.id ?? null,
      name: row?.name || '',
      description: row?.description || '',
    })
    setMasterDataFormError('')
  }

  const saveMasterDataForm = async (event) => {
    event.preventDefault()
    const name = masterDataForm.name.trim()
    if (!name) {
      setMasterDataFormError('A name is required.')
      return
    }

    if (programTypes.some((item) => item.id !== masterDataForm.id
      && item.name.toLowerCase() === name.toLowerCase())) {
      setMasterDataFormError('This program type already exists.')
      return
    }

    const next = masterDataForm.id === null
      ? [...programTypes, { id: Date.now(), name, description: masterDataForm.description.trim() }]
      : programTypes.map((item) => item.id === masterDataForm.id
        ? { ...item, name, description: masterDataForm.description.trim() }
        : item)
    setProgramTypes(next)
    persist({ programTypes: next }, 'Program Type')
    setMasterDataForm(null)
    setMasterDataFormError('')
  }

  const addProgramType = () => openMasterDataForm()
  const editProgramType = (row) => openMasterDataForm(row)

  const deleteProgramType = (id) => {
    const item = programTypes.find((programType) => programType.id === id)
    if (item) setDeleteTarget({ id, name: item.name })
  }

  const confirmMasterDataDelete = () => {
    if (!deleteTarget) return
    const next = programTypes.filter((item) => item.id !== deleteTarget.id)
    setProgramTypes(next)
    persist({ programTypes: next }, 'Program Type')
    setDeleteTarget(null)
  }

  const preview = useMemo(() => `${codeFormat.prefix}-${codeFormat.year}-${'1'.padStart(Number(codeFormat.sequenceLength) || 1, '0')}`, [codeFormat])

  if (loading) return <section className="program-settings-page"><p className="empty-table">Loading settings from the database...</p></section>

  return (
    <section className="program-settings-page">
      <div className="settings-page-header">
        <div className="settings-title-wrap"><div className="settings-icon">⚙</div><div><h2>{activeTab === 'Units' ? 'Unit Management' : activeTab === 'Training Master' ? 'Training Master' : activeTab || 'Settings'}</h2><p>{activeTab === 'Units' ? 'Add organizational units used by employees and SBU management.' : activeTab === 'Training Master' ? 'Manage reusable training courses, renewal intervals, and the program type assigned to each course.' : activeTab === 'Program Settings' ? 'Configure program type options, defaults, approval workflow and other program settings.' : activeTab ? 'Configure approval workflow and other application settings.' : 'Choose an area to manage application settings.'}</p></div></div>
        <div className="settings-breadcrumb">{activeTab ? <>Settings {'>'} {activeTab}</> : 'Settings'}</div>
      </div>
      {activeTab ? (
        <button type="button" className="settings-back-link" onClick={returnToSettingsCards}>← Back to Settings</button>
      ) : (
        <nav className="settings-shortcuts" aria-label="Settings">
          {settingsCards.map((card) => (
            <button
              key={card.title}
              type="button"
              className="settings-shortcut"
              onClick={() => card.view ? onNavigateToModule?.(card.view) : openSettingsCard(card.title)}
            >
              <span className="settings-shortcut-icon" aria-hidden="true">{card.icon}</span>
              <span><strong>{card.title}</strong><small>{card.description}</small></span>
              <span className="settings-shortcut-arrow" aria-hidden="true">›</span>
            </button>
          ))}
        </nav>
      )}
      {activeTab === 'Units' && <UnitSettings />}
      {activeTab === 'Training Master' && <>
        {message && <p className="settings-feedback success-message">{message}</p>}
        {error && <p className="settings-feedback error-message">{error}</p>}
        <TrainingMasterSettings programTypes={programTypes} />
      </>}
      {activeTab && activeTab !== 'Program Settings' && activeTab !== 'Units' && activeTab !== 'Training Master' && <SettingsSection tab={activeTab} />}
      {activeTab === 'Program Settings' && <>
      {message && <p className="settings-feedback success-message">{message}</p>}
      {error && <p className="settings-feedback error-message">{error}</p>}

      <div className="settings-card compact-card program-bulk-actions-card">
        <div className="bulk-actions program-bulk-actions">
          <button type="button" className="action-button" onClick={() => document.getElementById('program-settings-import').click()}>Import Programs (Excel)</button>
          <button type="button" className="action-button" onClick={() => download('/export/programs', 'programs.csv')}>Export Programs (Excel)</button>
          <input id="program-settings-import" hidden type="file" accept=".csv,.xlsx,.xls" onChange={async (event) => { const file = event.target.files?.[0]; if (!file) return; const body = new FormData(); body.append('file', file); const response = await fetch(`${import.meta.env.VITE_API_URL || 'http://localhost:8080/api'}/import/programs`, { method: 'POST', body }); if (!response.ok) setError(`Import failed: ${response.status}`); else setMessage('Programs imported successfully.'); event.target.value = '' }} />
        </div>
      </div>

      <SettingsTable title="Program Types" addLabel="Add Program Type" rows={programTypes} onAdd={addProgramType} onEdit={editProgramType} onDelete={deleteProgramType} />

      <div className="settings-status-grid">
        <div className="settings-card compact-card">
          <div className="card-header"><h3>Program Status</h3></div>
          <div className="status-buttons">
            {statuses.map((status) => (
              <span key={status} className={`status-chip ${status.toLowerCase()}`}>{status}</span>
            ))}
          </div>
          <button type="button" className="secondary-btn" onClick={addProgramStatus}>Manage Statuses</button>
        </div>
      </div>

      <div className="settings-bottom-grid">
        <div className="settings-card settings-form-card">
          <div className="card-header"><h3>Default Program Settings</h3></div>
          <div className="field-grid">
            <Field label="Default Duration (Days)" type="number" value={defaults.durationDays} onChange={(value) => setDefaults({ ...defaults, durationDays: Number(value) })} />
            <Field label="Default Start Time" type="time" value={defaults.startTime} onChange={(value) => setDefaults({ ...defaults, startTime: value })} />
            <Field label="Default End Time" type="time" value={defaults.endTime} onChange={(value) => setDefaults({ ...defaults, endTime: value })} />
            <Field label="Default Hall" value={defaults.hall} onChange={(value) => setDefaults({ ...defaults, hall: value })} placeholder="Select Hall" />
          </div>
          <button type="button" className="primary-btn wide-btn" disabled={saving === 'Default settings'} onClick={() => persist({ defaults }, 'Default settings')}>{saving === 'Default settings' ? 'Saving...' : 'Save Default Settings'}</button>
        </div>

        <div className="settings-card settings-form-card">
          <div className="card-header"><h3>Program Rules</h3></div>
          <div className="rule-list">
            {[['requireNominationApproval', 'Require nomination approval'], ['limitParticipants', 'Limit participants per program'], ['allowWaitlist', 'Allow waitlist'], ['allowExternalParticipants', 'Allow external participants'], ['autoCloseNominations', 'Auto-close nominations']].map(([key, label]) => <button type="button" className="rule-toggle" key={key} onClick={() => setRules({ ...rules, [key]: !rules[key] })}><span>{label}</span><span className={`toggle ${rules[key] ? 'on' : ''}`}><span className="toggle-knob" /></span></button>)}
            <div className="rule-numbers"><Field label="Minimum Participants" type="number" value={rules.minimumParticipants} onChange={(value) => setRules({ ...rules, minimumParticipants: Number(value) })} /><Field label="Maximum Participants" type="number" value={rules.maximumParticipants} onChange={(value) => setRules({ ...rules, maximumParticipants: Number(value) })} /></div>
          </div>
          <button type="button" className="primary-btn wide-btn" disabled={saving === 'Rules'} onClick={() => persist({ rules }, 'Rules')}>{saving === 'Rules' ? 'Saving...' : 'Save Rules'}</button>
        </div>

        <div className="settings-card settings-form-card code-card">
          <div className="card-header"><h3>Program Code Format</h3></div>
          <div className="code-format-body">
            <label><span>Code Preview</span><div className="preview-box">{preview}</div></label>
            <div className="format-row"><Field label="Prefix" value={codeFormat.prefix} onChange={(value) => setCodeFormat({ ...codeFormat, prefix: value.toUpperCase() })} /><Field label="Year" type="number" value={codeFormat.year} onChange={(value) => setCodeFormat({ ...codeFormat, year: Number(value) })} /></div>
            <div className="format-row"><Field label="Sequence Length" type="number" value={codeFormat.sequenceLength} onChange={(value) => setCodeFormat({ ...codeFormat, sequenceLength: Number(value) })} /></div>
            <div className="code-note">Program code will be generated automatically using the saved format.</div>
          </div>
          <button type="button" className="primary-btn wide-btn" disabled={saving === 'Code format'} onClick={() => persist({ codeFormat }, 'Code format')}>{saving === 'Code format' ? 'Saving...' : 'Save Format'}</button>
        </div>
      </div>

      </>}
      {masterDataForm && (
        <div className="employee-modal-backdrop settings-master-data-backdrop" role="presentation">
          <form
            className="employee-modal master-data-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="master-data-form-title"
            onSubmit={saveMasterDataForm}
          >
            <div className="panel-title">
              <span id="master-data-form-title" className="panel-label">
                {masterDataForm.id === null ? 'Add' : 'Edit'} Program Type
              </span>
              <button type="button" className="close-detail" aria-label="Close editor" onClick={() => setMasterDataForm(null)}>×</button>
            </div>
            <label>
              <span>Program Type <span className="required-mark" aria-hidden="true">*</span></span>
              <input
                autoFocus
                required
                maxLength={50}
                value={masterDataForm.name}
                onChange={(event) => {
                  setMasterDataForm({ ...masterDataForm, name: event.target.value })
                  setMasterDataFormError('')
                }}
              />
            </label>
            <label>
              <span>Description</span>
              <input
                value={masterDataForm.description}
                onChange={(event) => setMasterDataForm({ ...masterDataForm, description: event.target.value })}
              />
            </label>
            {masterDataFormError && <p className="field-warning" role="alert">{masterDataFormError}</p>}
            <div className="unit-form-actions">
              <button type="button" className="secondary-btn" onClick={() => setMasterDataForm(null)}>Cancel</button>
              <button type="submit" className="primary-btn" disabled={Boolean(saving)}>{saving ? 'Saving...' : 'Save'}</button>
            </div>
          </form>
        </div>
      )}
      {deleteTarget && (
        <ConfirmDialog
          title="Delete Program Type?"
          message={`Delete "${deleteTarget.name}"? This action cannot be undone.`}
          onCancel={() => setDeleteTarget(null)}
          onConfirm={confirmMasterDataDelete}
        />
      )}
    </section>
  )
}

function UnitSettings() {
  const [units, setUnits] = useState([])
  const [form, setForm] = useState({ code: '', name: '', description: '' })
  const [editingUnit, setEditingUnit] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')

  useEffect(() => {
    getUnits()
      .then((response) => setUnits(response.items || []))
      .catch((requestError) => setError(requestError.message))
      .finally(() => setLoading(false))
  }, [])

  async function submit(event) {
    event.preventDefault()
    setSaving(true)
    setError('')
    setMessage('')
    try {
      const request = {
        ...form,
        code: form.code.trim().toUpperCase(),
        name: form.name.trim(),
        description: form.description.trim(),
      }
      const unit = editingUnit
        ? await updateUnit(editingUnit.id, request)
        : await createUnit(request)
      setUnits((current) => (editingUnit
        ? current.map((item) => item.id === unit.id ? unit : item)
        : [...current, unit]).sort((first, second) => first.name.localeCompare(second.name)))
      setForm({ code: '', name: '', description: '' })
      setMessage(`${unit.name} was ${editingUnit ? 'updated' : 'added'} successfully.`)
      setEditingUnit(null)
    } catch (requestError) {
      setError(requestError.message)
    } finally {
      setSaving(false)
    }
  }

  function editUnit(unit) {
    setEditingUnit(unit)
    setForm({ code: unit.code, name: unit.name, description: unit.description || '' })
    setError('')
    setMessage('')
  }

  function cancelEdit() {
    setEditingUnit(null)
    setForm({ code: '', name: '', description: '' })
    setError('')
  }

  async function removeUnit() {
    if (!deleteTarget) return
    setError('')
    setMessage('')
    try {
      await deleteUnit(deleteTarget.id)
      setUnits((current) => current.filter((unit) => unit.id !== deleteTarget.id))
      setMessage(`${deleteTarget.name} was deleted.`)
      if (editingUnit?.id === deleteTarget.id) cancelEdit()
    } catch (requestError) {
      setError(requestError.message)
    } finally {
      setDeleteTarget(null)
    }
  }

  const unitForm = (
    <form className={`unit-settings-form ${editingUnit ? 'employee-modal master-data-modal' : ''}`} onSubmit={submit}>
      {editingUnit && <div className="panel-title"><span className="panel-label">Edit Unit</span><button type="button" className="close-detail" aria-label="Close unit editor" onClick={cancelEdit}>×</button></div>}
      <label>
        <span>Unit Name <span className="required-mark" aria-hidden="true">*</span></span>
        <input required maxLength={100} value={form.name} onChange={(event) => setForm({ ...form, name: event.target.value })} />
      </label>
      <label>
        <span>Unit Code <span className="required-mark" aria-hidden="true">*</span></span>
        <input required maxLength={20} value={form.code} onChange={(event) => setForm({ ...form, code: event.target.value.toUpperCase() })} />
      </label>
      <label className="unit-description-field">
        <span>Description</span>
        <textarea rows="3" value={form.description} onChange={(event) => setForm({ ...form, description: event.target.value })} />
      </label>
      {error && <p className="settings-feedback error-message" role="alert">{error}</p>}
      {message && !editingUnit && <p className="settings-feedback success-message" role="status">{message}</p>}
      <div className="unit-form-actions">
        <button type="submit" className="primary-btn" disabled={saving}>{saving ? 'Saving...' : editingUnit ? 'Save Changes' : 'Add Unit'}</button>
        {editingUnit && <button type="button" className="action-secondary" onClick={cancelEdit} disabled={saving}>Cancel</button>}
      </div>
    </form>
  )

  return (
    <div className="settings-top-grid unit-settings-grid">
      {!editingUnit && <div className="settings-card settings-card-large">
        <div className="card-header"><h3>Add Unit</h3></div>
        {unitForm}
      </div>}
      <div className="settings-card settings-card-large">
        <div className="card-header"><h3>Units</h3><span>{units.length} total</span></div>
        <div className="table-wrap">
          {loading ? <p className="empty-table">Loading units...</p>
            : error && !units.length ? <p className="empty-table">{error}</p>
              : units.length ? <table>
                <thead><tr><th>Unit Name</th><th>Unit Code</th><th>Description</th><th>Status</th><th>Actions</th></tr></thead>
                <tbody>{units.map((unit) => <tr key={unit.id}>
                  <td>{unit.name}</td>
                  <td>{unit.code}</td>
                  <td>{unit.description || '-'}</td>
                  <td><span className="status-pill success">{unit.status}</span></td>
                  <td><div className="unit-row-actions">
                    <button type="button" className="action-secondary" onClick={() => editUnit(unit)}>Edit</button>
                    <button type="button" className="delete-action" onClick={() => setDeleteTarget(unit)}>Delete</button>
                  </div></td>
                </tr>)}</tbody>
              </table>
                : <p className="empty-table">No units found. Add the first unit using the form.</p>}
        </div>
      </div>
      {deleteTarget && <ConfirmDialog
        message={`Delete ${deleteTarget.name}? It cannot be deleted while SBUs are assigned to it.`}
        onCancel={() => setDeleteTarget(null)}
        onConfirm={removeUnit}
      />}
      {editingUnit && <div className="employee-modal-backdrop" role="presentation">{unitForm}</div>}
    </div>
  )
}

function TrainingMasterSettings({ programTypes }) {
  const [trainings, setTrainings] = useState([])
  const [form, setForm] = useState({
    code: '',
    name: '',
    programType: '',
    description: '',
    repeatAfterYears: '',
    active: true,
  })
  const [editingTraining, setEditingTraining] = useState(null)
  const [customRepeatInterval, setCustomRepeatInterval] = useState(false)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [importing, setImporting] = useState(false)
  const [exportingExcel, setExportingExcel] = useState(false)
  const [importMessage, setImportMessage] = useState('')
  const [importError, setImportError] = useState('')
  const [importPreview, setImportPreview] = useState(null)
  const importInput = useRef(null)

  useEffect(() => {
    getTrainingMaster()
      .then((response) => {
        const items = response.items || []
        setTrainings(items)
        if (items.some((item) => !Object.hasOwn(item, 'programType'))) {
          setError('The backend is outdated and does not return Program Type. Restart it before saving Training Master records.')
        }
      })
      .catch((requestError) => setError(requestError.message))
      .finally(() => setLoading(false))
  }, [])

  const repeatYearOptions = [...new Set([
    ...standardRepeatIntervals,
    ...trainings.map((training) => training.repeatAfterYears)
      .filter((years) => Number.isInteger(years) && years >= 0),
  ])].sort((first, second) => first - second)

  async function submit(event) {
    event.preventDefault()
    setSaving(true)
    setError('')
    setMessage('')
    try {
      const request = {
        ...form,
        code: form.code.trim().toUpperCase(),
        name: form.name.trim(),
        programType: form.programType.trim(),
        description: form.description.trim() || null,
        repeatAfterYears: form.repeatAfterYears === '' ? null : Number(form.repeatAfterYears),
      }
      const training = editingTraining
        ? await updateTrainingMaster(editingTraining.id, request)
        : await createTrainingMaster(request)
      if (training.programType !== request.programType) {
        throw new Error('The backend did not save the selected Program Type. Restart it and try again.')
      }
      setTrainings((current) => (editingTraining
        ? current.map((item) => item.id === training.id ? training : item)
        : [...current, training]).sort((first, second) => first.name.localeCompare(second.name)))
      setMessage(`${training.name} was ${editingTraining ? 'updated' : 'added'} successfully.`)
      resetForm()
    } catch (requestError) {
      setError(requestError.message)
    } finally {
      setSaving(false)
    }
  }

  function resetForm() {
    setEditingTraining(null)
    setCustomRepeatInterval(false)
    setForm({ code: '', name: '', programType: '', description: '', repeatAfterYears: '', active: true })
  }

  function editTraining(training) {
    setEditingTraining(training)
    setForm({
      code: training.code,
      name: training.name,
      programType: training.programType || '',
      description: training.description || '',
      repeatAfterYears: training.repeatAfterYears == null ? '' : String(training.repeatAfterYears),
      active: training.active,
    })
    setCustomRepeatInterval(false)
    setError('')
    setMessage('')
  }

  async function removeTraining() {
    if (!deleteTarget) return
    setError('')
    setMessage('')
    try {
      await deleteTrainingMaster(deleteTarget.id)
      setTrainings((current) => current.filter((training) => training.id !== deleteTarget.id))
      setMessage(`${deleteTarget.name} was deleted.`)
      if (editingTraining?.id === deleteTarget.id) resetForm()
    } catch (requestError) {
      setError(requestError.message)
    } finally {
      setDeleteTarget(null)
    }
  }

  async function handleImport(event) {
    const file = event.target.files?.[0]
    if (!file) return

    setImporting(true)
    setImportMessage('')
    setImportError('')
    try {
      const filename = file.name.toLowerCase()
      let rows
      if (filename.endsWith('.csv')) {
        rows = parseCsv(await file.text())
      } else if (filename.endsWith('.xls') || filename.endsWith('.xlsx')) {
        const body = new FormData()
        body.append('file', file)
        const response = await fetch(`${API_BASE_URL}/import/training-master/preview`, {
          method: 'POST',
          body,
        })
        const result = await response.json().catch(() => ({}))
        if (!response.ok) throw new Error(result.message || `Excel preview failed: ${response.status}`)
        if (!Array.isArray(result.rows)) throw new Error('The server returned an invalid Excel preview.')
        rows = result.rows
      } else {
        throw new Error('Please select a CSV, XLS, or XLSX file.')
      }

      if (!rows.length) throw new Error('The selected file is empty.')
      const headers = rows[0].map((header) => header.trim().toLowerCase().replace(/[^a-z0-9]/g, ''))
      const column = (...names) => headers.findIndex((header) => names.includes(header))
      const codeColumn = column('code', 'trainingcode')
      const nameColumn = column('name', 'trainingname')
      const programTypeColumn = column('programtype', 'type')
      const descriptionColumn = column('description')
      const repeatColumn = column('repeatafteryears')
      const activeColumn = column('active', 'status')
      if (codeColumn < 0 || nameColumn < 0) {
        throw new Error('CSV must include Training Code and Training Name columns.')
      }

      const seenCodes = new Set()
      const existingByCode = new Map(trainings.map((training) => [
        String(training.code || '').trim().toUpperCase(),
        training,
      ]))
      const previewRows = []
      for (let index = 1; index < rows.length; index += 1) {
        const row = rows[index]
        const value = (columnIndex) => columnIndex < 0 ? '' : String(row[columnIndex] || '').trim()
        const code = value(codeColumn).toUpperCase()
        const name = value(nameColumn)
        const programTypeValue = value(programTypeColumn)
        const description = value(descriptionColumn)
        const repeatValue = value(repeatColumn)
        const activeValue = value(activeColumn).toLowerCase()
        const issues = []
        const duplicateInFile = code ? seenCodes.has(code) : false
        if (code) seenCodes.add(code)
        if (!code || !name) issues.push('Training Code and Training Name are required.')
        if (code.length > 50 || name.length > 200) issues.push('Code must be at most 50 characters and name at most 200.')
        const configuredType = programTypes.find((item) => item.name.toLowerCase() === programTypeValue.toLowerCase())
        if (!programTypeValue) issues.push('Program Type is required.')
        else if (!configuredType) issues.push(`Program Type "${programTypeValue}" is not configured in Program Settings.`)

        let repeatAfterYears = null
        if (repeatValue) {
          if (!/^\d+$/.test(repeatValue) || Number(repeatValue) > 2147483647) {
            issues.push('Repeat After (Years) must be a non-negative whole number.')
          } else {
            repeatAfterYears = Number(repeatValue)
          }
        }

        const activeValues = {
          true: true, '1': true, yes: true, active: true,
          false: false, '0': false, no: false, inactive: false,
        }
        if (activeValue && !Object.hasOwn(activeValues, activeValue)) {
          issues.push('Active must be TRUE/FALSE, YES/NO, 1/0, or Active/Inactive.')
        }

        const existing = existingByCode.get(code)
        const status = issues.length ? 'invalid' : existing || duplicateInFile ? 'existing' : 'new'
        const reason = issues.length
          ? issues.join(' ')
          : existing
            ? `Code already exists${existing.name ? ` as "${existing.name}"` : ''}.`
            : duplicateInFile ? 'Duplicate code in this file.' : ''
        previewRows.push({
          record: index + 1,
          code,
          name,
          programType: configuredType?.name || programTypeValue,
          description: description || null,
          repeatAfterYears,
          active: activeValue ? activeValues[activeValue] : true,
          status,
          reason,
        })
      }

      setImportPreview({ filename: file.name, rows: previewRows })
    } catch (requestError) {
      setImportError(requestError.message)
    } finally {
      event.target.value = ''
      setImporting(false)
    }
  }

  async function confirmImport(event) {
    event.preventDefault()
    if (!importPreview || importing) return

    const newRows = importPreview.rows.filter((row) => row.status === 'new')
    if (!newRows.length) {
      setImportMessage('No new records to import. Existing and invalid records were skipped.')
      setImportPreview(null)
      return
    }

    setImporting(true)
    setImportMessage('')
    setImportError('')
    const failures = []
    let importedCount = 0
    for (const row of newRows) {
      try {
        await createTrainingMaster({
          code: row.code,
          name: row.name,
          programType: row.programType,
          description: row.description,
          repeatAfterYears: row.repeatAfterYears,
          active: row.active,
        })
        importedCount += 1
      } catch (requestError) {
        failures.push(`Record ${row.record}: ${requestError.message}`)
      }
    }

    if (importedCount) {
      try {
        const response = await getTrainingMaster()
        setTrainings(response.items || [])
      } catch (requestError) {
        failures.push(`Imported records, but the list could not be refreshed: ${requestError.message}`)
      }
    }

    const existingCount = importPreview.rows.filter((row) => row.status === 'existing').length
    const invalidCount = importPreview.rows.filter((row) => row.status === 'invalid').length
    setImportMessage(
      `${importedCount} new record${importedCount === 1 ? '' : 's'} imported; ${existingCount} existing and ${invalidCount} invalid record${existingCount + invalidCount === 1 ? '' : 's'} skipped.`,
    )
    if (failures.length) {
      const remainingCount = failures.length - 5
      setImportError(`${failures.slice(0, 5).join(' ')}${remainingCount > 0 ? ` And ${remainingCount} more error${remainingCount === 1 ? '' : 's'}.` : ''}`)
    }
    setImportPreview(null)
    setImporting(false)
  }

  function handleExport(filename = 'training-master.csv', template = false) {
    setImportMessage('')
    setImportError('')
    try {
      exportTrainingMaster(template ? [] : trainings, filename)
      setImportMessage(template
        ? 'Training Master CSV template downloaded.'
        : `${trainings.length} training record${trainings.length === 1 ? '' : 's'} exported successfully.`)
    } catch (requestError) {
      setImportError(requestError.message)
    }
  }

  async function handleExcelExport() {
    setImportMessage('')
    setImportError('')
    setExportingExcel(true)
    try {
      const response = await fetch(`${API_BASE_URL}/training-master/export.xlsx`)
      if (!response.ok) {
        const result = await response.json().catch(() => ({}))
        throw new Error(result.message || `Excel export failed: ${response.status}`)
      }
      const url = URL.createObjectURL(await response.blob())
      const link = document.createElement('a')
      link.href = url
      link.download = 'training-master.xlsx'
      link.click()
      window.setTimeout(() => URL.revokeObjectURL(url), 0)
      setImportMessage(`${trainings.length} training record${trainings.length === 1 ? '' : 's'} exported successfully to Excel.`)
    } catch (requestError) {
      setImportError(requestError.message)
    } finally {
      setExportingExcel(false)
    }
  }

  const importPreviewCounts = importPreview?.rows.reduce((counts, row) => {
    counts[row.status] += 1
    return counts
  }, { new: 0, existing: 0, invalid: 0 })

  const trainingForm = (
    <form className={`unit-settings-form ${editingTraining ? 'employee-modal master-data-modal' : ''}`} onSubmit={submit}>
      {editingTraining && <div className="panel-title"><span className="panel-label">Edit Training</span><button type="button" className="close-detail" aria-label="Close training editor" onClick={() => { resetForm(); setError(''); setMessage('') }}>×</button></div>}
      <label>
        <span>Training Name <span className="required-mark" aria-hidden="true">*</span></span>
        <input required maxLength={200} value={form.name} onChange={(event) => setForm({ ...form, name: event.target.value })} />
      </label>
      <label>
        <span>Training Code <span className="required-mark" aria-hidden="true">*</span></span>
        <input required maxLength={50} value={form.code} onChange={(event) => setForm({ ...form, code: event.target.value.toUpperCase() })} />
      </label>
      <label>
        <span>Program Type <span className="required-mark" aria-hidden="true">*</span></span>
        <select required value={form.programType} onChange={(event) => setForm({ ...form, programType: event.target.value })}>
          <option value="">Select Program Type</option>
          {programTypes.map((programType) => <option key={programType.id} value={programType.name}>{programType.name}</option>)}
        </select>
        {!programTypes.length && <small className="form-error">Add a program type in Program Settings before creating training records.</small>}
      </label>
      <label>
        <span>Repeat After (Years)</span>
        <select
          value={customRepeatInterval ? 'custom' : form.repeatAfterYears}
          onChange={(event) => {
            const value = event.target.value
            setCustomRepeatInterval(value === 'custom')
            if (value !== 'custom') setForm({ ...form, repeatAfterYears: value })
          }}
        >
          <option value="">No repeat</option>
          {repeatYearOptions.map((years) => <option key={years} value={years}>{years} {years === 1 ? 'year' : 'years'}</option>)}
          <option value="custom">Custom...</option>
        </select>
        {customRepeatInterval && <input
          type="number"
          min="0"
          step="1"
          aria-label="Custom repeat interval in years"
          value={form.repeatAfterYears}
          onChange={(event) => setForm({ ...form, repeatAfterYears: event.target.value })}
        />}
      </label>
      <label className="training-master-active">
        <span>Active</span>
        <input type="checkbox" checked={form.active} onChange={(event) => setForm({ ...form, active: event.target.checked })} />
      </label>
      <label className="unit-description-field">
        <span>Description</span>
        <textarea rows="3" value={form.description} onChange={(event) => setForm({ ...form, description: event.target.value })} />
      </label>
      {error && <p className="settings-feedback error-message" role="alert">{error}</p>}
      {message && !editingTraining && <p className="settings-feedback success-message" role="status">{message}</p>}
      <div className="unit-form-actions">
        <button type="submit" className="primary-btn" disabled={saving || !programTypes.length}>{saving ? 'Saving...' : editingTraining ? 'Save Changes' : 'Add Training'}</button>
        {editingTraining && <button type="button" className="action-secondary" onClick={() => { resetForm(); setError(''); setMessage('') }} disabled={saving}>Cancel</button>}
      </div>
    </form>
  )

  return (
    <>
    <div className="settings-top-grid unit-settings-grid">
      {!editingTraining && <div className="settings-card settings-card-large">
        <div className="card-header"><h3>Add Training</h3></div>
        {trainingForm}
      </div>}
      <div className="settings-card settings-card-large">
        <div className="card-header training-master-card-header">
          <h3>Training Master</h3>
          <div className="training-master-actions">
            <span>{trainings.length} total</span>
            <button type="button" className="action-secondary" onClick={() => importInput.current?.click()} disabled={loading || importing || exportingExcel}>{importing ? 'Preparing...' : 'Import CSV / Excel'}</button>
            <input ref={importInput} type="file" accept=".csv,.xls,.xlsx" hidden onChange={handleImport} />
            <button type="button" className="action-secondary" onClick={() => handleExport()} disabled={loading || importing || exportingExcel}>Export CSV</button>
            <button type="button" className="action-secondary" onClick={handleExcelExport} disabled={loading || importing || exportingExcel}>{exportingExcel ? 'Exporting...' : 'Export Excel'}</button>
            <button type="button" className="action-secondary" onClick={() => handleExport('training-master-template.csv', true)} disabled={loading || importing || exportingExcel}>CSV Template</button>
          </div>
        </div>
        {importMessage && <p className="settings-feedback success-message" role="status">{importMessage}</p>}
        {importError && <p className="settings-feedback error-message" role="alert">{importError}</p>}
        <div className="table-wrap">
          {loading ? <p className="empty-table">Loading training records...</p>
            : error && !trainings.length ? <p className="empty-table">{error}</p>
              : trainings.length ? <table>
              <thead><tr><th>Training Name</th><th>Code</th><th>Program Type</th><th>Description</th><th>Repeat (Years)</th><th>Status</th><th>Actions</th></tr></thead>
                <tbody>{trainings.map((training) => <tr key={training.id}>
                  <td>{training.name}</td>
                  <td>{training.code || '-'}</td>
                  <td>{training.programType || '-'}</td>
                <td>{training.description || '-'}</td>
                  <td>{training.repeatAfterYears ?? '-'}</td>
                  <td><span className={`status-pill ${training.active ? 'success' : ''}`}>{training.active ? 'Active' : 'Inactive'}</span></td>
                  <td><div className="unit-row-actions">
                    <button type="button" className="action-secondary" onClick={() => editTraining(training)}>Edit</button>
                    <button type="button" className="delete-action" onClick={() => setDeleteTarget(training)}>Delete</button>
                  </div></td>
                </tr>)}</tbody>
              </table>
                : <p className="empty-table">No training records found. Add the first training using the form.</p>}
        </div>
      </div>
    </div>
      {deleteTarget && <ConfirmDialog
        message={`Delete ${deleteTarget.name}? It cannot be deleted while programs use it.`}
        onCancel={() => setDeleteTarget(null)}
        onConfirm={removeTraining}
      />}
      {editingTraining && <div className="employee-modal-backdrop" role="presentation">{trainingForm}</div>}
      {importPreview && <div className="employee-modal-backdrop" role="presentation">
        <form
          className="employee-modal master-data-modal training-import-preview"
          role="dialog"
          aria-modal="true"
          aria-labelledby="training-import-preview-title"
          onSubmit={confirmImport}
        >
          <div className="panel-title">
            <span className="panel-label" id="training-import-preview-title">Review Training Master Import</span>
            <button type="button" className="close-detail" aria-label="Close import preview" disabled={importing} onClick={() => setImportPreview(null)}>×</button>
          </div>
          <p>File: {importPreview.filename}. Review existing and new records before saving.</p>
          <div className="training-import-summary">
            <span>{importPreviewCounts.new} new</span>
            <span>{importPreviewCounts.existing} already exist / duplicate</span>
            <span>{importPreviewCounts.invalid} invalid</span>
          </div>
          <div className="training-import-table-wrap">
            {importPreview.rows.length ? <table>
              <thead><tr><th>Code</th><th>Training Name</th><th>Import Status</th><th>Details</th></tr></thead>
              <tbody>{importPreview.rows.map((row) => (
                <tr key={`${row.record}-${row.code}`}>
                  <td>{row.code || '-'}</td>
                  <td>{row.name || '-'}</td>
                  <td><span className={`training-import-status ${row.status}`}>{row.status === 'new' ? 'New' : row.status === 'existing' ? 'Already exists' : 'Invalid'}</span></td>
                  <td>{row.reason || 'Will be imported after confirmation.'}</td>
                </tr>
              ))}</tbody>
            </table> : <p className="empty-table">This CSV has no training records to import.</p>}
          </div>
          <div className="unit-form-actions training-import-actions">
            <button type="button" className="action-secondary" disabled={importing} onClick={() => setImportPreview(null)}>Cancel</button>
            {importPreviewCounts.new
              ? <button type="submit" className="primary-btn" autoFocus disabled={importing}>{importing ? 'Saving...' : `OK - Import ${importPreviewCounts.new} New`}</button>
              : <button type="button" className="primary-btn" autoFocus onClick={() => setImportPreview(null)}>OK</button>}
          </div>
        </form>
      </div>}
    </>
  )
}

const sectionDefaults = {
  General: {
    title: 'General Settings',
    description: 'Basic system configuration and default values.',
    fields: [
      ['organizationName', 'Organization Name', 'Bharat Electronics Limited (BEL)'],
      ['wing', 'Wing / Department', 'Quality Wing'],
      ['academicYear', 'Academic / Calendar Year', '2026'],
      ['timeFormat', 'Time Format', '24 Hour (HH:MM)'],
      ['recordsPerPage', 'Records Per Page', '10'],
    ],
  },
  'Nomination Settings': {
    title: 'Nomination Settings',
    description: 'Configure nomination process and participant limits.',
    fields: [
      ['requireApproval', 'Require Approval for Nominations', true],
      ['allowInternal', 'Allow Internal Participants', true],
      ['allowExternal', 'Allow External Participants', true],
      ['allowWaitlist', 'Allow Waitlist', false],
      ['allowMultiple', 'Allow Multiple Nominations per User', true],
      ['minimumParticipants', 'Minimum Participants per Program', 5],
      ['maximumParticipants', 'Maximum Participants per Program', 100],
      ['startDays', 'Nomination Start Days Before Program', 30],
      ['endDays', 'Nomination End Days Before Program', 3],
      ['defaultStatus', 'Default Nomination Status', 'Pending'],
    ],
  },
  'Attendance Settings': {
    title: 'Attendance Settings',
    description: 'Configure attendance rules and calculations.',
    fields: [
      ['mandatory', 'Mandatory Attendance', true],
      ['minimumCompletion', 'Minimum Attendance % for Completion', 75],
      ['partialDay', 'Allow Partial Day Attendance', true],
      ['markingMethod', 'Attendance Marking Method', 'Manual + Bulk Upload'],
      ['allowEarlyMark', 'Allow Faculty to Mark Attendance', false],
      ['selfAttendance', 'Allow Self Attendance (Employee)', false],
      ['gracePeriod', 'Grace Period (Minutes)', 15],
      ['defaultStatus', 'Default Attendance Status', 'Present'],
    ],
  },
  'Hall Settings': {
    title: 'Hall Settings',
    description: 'Configure hall details, booking rules and availability.',
    fields: [
      ['availableHalls', 'Halls Available', 'Kavere (25), Thangabhadra (60)'],
      ['checkAvailability', 'Check Hall Availability', true],
      ['bufferMinutes', 'Buffer Time Between Programs', 30],
      ['allowOverlap', 'Allow Overlapping Bookings', false],
      ['advanceBooking', 'Advance Booking (Days)', 90],
      ['defaultSetup', 'Default Setup Time (Minutes)', 30],
      ['defaultCleanup', 'Default Cleanup Time (Minutes)', 30],
    ],
  },
  'Approval Workflow': {
    title: 'Approval Workflow',
    description: 'Configure multi-level approval for programs and nominations.',
    fields: [
      ['programApproval', 'Enable Program Approval', true],
      ['nominationApproval', 'Enable Nomination Approval', true],
      ['autoApproveDays', 'Auto Approve if No Action (Days)', 3],
      ['sendApprovalNotification', 'Send Notification on Approval', true],
    ],
  },
  Notifications: {
    title: 'Notification Settings',
    description: 'Configure email and in-app notifications.',
    fields: [
      ['newProgram', 'New Program Created', true],
      ['programApproval', 'Program Approval', true],
      ['newNomination', 'New Nomination', true],
      ['nominationDecision', 'Nomination Approval / Rejection', true],
      ['attendanceReminder', 'Attendance Reminder', true],
      ['programReminder', 'Program Reminder (Before Start)', true],
      ['programCompletion', 'Program Completion', true],
      ['feedbackRequest', 'Feedback Request', true],
      ['hallConfirmation', 'Hall Booking Confirmation', true],
      ['systemAlerts', 'System Alerts (Backup, Errors)', true],
    ],
  },
}

function SettingsSection({ tab }) {
  const config = sectionDefaults[tab]
  const [values, setValues] = useState(Object.fromEntries(config.fields))
  const [saved, setSaved] = useState(false)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    getSettings(tab.toLowerCase().replaceAll(' ', '-'))
      .then(({ values: stored = {} }) => setValues((current) => ({ ...current, ...stored })))
      .catch(() => {})
  }, [tab])

  const update = (key, value) => setValues((current) => ({ ...current, [key]: value }))
  const selectLogo = (event) => {
    const file = event.target.files?.[0]
    if (!file) return
    if (!file.type.startsWith('image/')) {
      window.alert('Please select an image file.')
      return
    }
    if (file.size > 1024 * 1024) {
      window.alert('Please select an image smaller than 1 MB.')
      return
    }
    const reader = new FileReader()
    reader.onload = () => update('logo', reader.result)
    reader.readAsDataURL(file)
  }
  const save = async () => {
    setSaving(true)
    setSaved(false)
    try {
      await updateSettings(tab.toLowerCase().replaceAll(' ', '-'), values)
      setSaved(true)
      if (tab === 'General') {
        window.dispatchEvent(new CustomEvent('nalanda:general-settings-updated', { detail: values }))
      }
    } catch (requestError) {
      window.alert(requestError.message)
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className={`settings-section-grid ${tab === 'General' ? 'general-section-grid' : ''}`}>
      <div className="settings-card settings-section-card">
        <div className="card-header"><h3>{config.title}</h3></div>
        <p className="settings-section-description">{config.description}</p>
        {tab === 'General' && <div className="branding-upload">
          <div className="branding-preview">{values.logo ? <img src={values.logo} alt="Selected organization logo" /> : <span>BEL</span>}</div>
          <div><strong>Organization Logo &amp; Favicon</strong><p>Upload an image to use in the application header, sidebar and browser tab.</p><input type="file" accept="image/png,image/jpeg,image/svg+xml,image/webp" onChange={selectLogo} /></div>
        </div>}
        <div className="settings-section-fields">
          {config.fields.map(([key, label, defaultValue]) => (
            typeof defaultValue === 'boolean'
              ? <button type="button" className="rule-toggle" key={key} onClick={() => update(key, !values[key])}><span>{label}</span><span className={`toggle ${values[key] ? 'on' : ''}`}><span className="toggle-knob" /></span></button>
              : key === 'academicYear'
                ? <SelectField key={key} label={label} value={values[key]} onChange={(value) => update(key, value)} options={yearOptions()} />
                : key === 'timeFormat'
                  ? <SelectField key={key} label={label} value={values[key]} onChange={(value) => update(key, value)} options={['12 Hour (hh:mm AM/PM)', '24 Hour (HH:MM)']} />
              : <Field key={key} label={label} value={values[key]} onChange={(value) => update(key, value)} />
          ))}
        </div>
        <button type="button" className="primary-btn wide-btn" onClick={save} disabled={saving}>{saving ? 'Saving...' : 'Save Changes'}</button>
        {saved && <p className="settings-saved">Saved successfully.</p>}
      </div>
      {tab === 'Approval Workflow' && <div className="settings-card settings-section-card"><div className="card-header"><h3>Approval Levels</h3><button type="button" className="primary-small-btn" onClick={() => window.alert('Approval level added. Configure the new level in the workflow settings.')}>+ Add Level</button></div><div className="approval-level"><span>1</span><input defaultValue="Program Coordinator" /><button type="button" className="icon-btn delete" onClick={(event) => event.currentTarget.parentElement.remove()}>🗑</button></div><div className="approval-level"><span>2</span><input defaultValue="Admin - Quality Wing" /><button type="button" className="icon-btn delete" onClick={(event) => event.currentTarget.parentElement.remove()}>🗑</button></div></div>}
      {tab === 'Notifications' && <div className="settings-card settings-section-card"><div className="card-header"><h3>Notification Channels</h3></div><div className="channel-choice"><label><input type="checkbox" defaultChecked /> Email Notifications</label><label><input type="checkbox" defaultChecked /> In-App Notifications</label></div><p className="settings-section-description">Notification preferences are stored with the notification settings above.</p></div>}
    </div>
  )
}

function yearOptions() {
  const currentYear = new Date().getFullYear()
  return Array.from({ length: 7 }, (_, index) => String(currentYear - 2 + index))
}

function SelectField({ label, value, onChange, options }) {
  return <label><span>{label}</span><select value={value ?? ''} onChange={(event) => onChange(event.target.value)}>{options.map((option) => <option key={option} value={option}>{option}</option>)}</select></label>
}

function Field({ label, type = 'text', value, onChange, placeholder }) {
  return <label><span>{label}</span><input type={type} value={value ?? ''} placeholder={placeholder} onChange={(event) => onChange(event.target.value)} /></label>
}

function SettingsTable({ title, addLabel, rows, onAdd, onEdit, onDelete }) {
  return <div className="settings-card settings-card-large"><div className="card-header"><h3>{title}</h3><button type="button" className="primary-small-btn" onClick={onAdd}>+ {addLabel}</button></div><div className="table-wrap"><table><thead><tr><th>#</th><th>Program Type</th><th>Description</th><th>Actions</th></tr></thead><tbody>{rows.map((row, index) => <tr key={row.id}><td>{index + 1}</td><td>{row.name}</td><td>{row.description}</td><td className="action-cell"><button type="button" className="icon-btn edit" aria-label={`Edit ${row.name}`} onClick={() => onEdit(row)}>✎</button><button type="button" className="icon-btn delete" aria-label={`Delete ${row.name}`} onClick={() => onDelete(row.id)}>🗑</button></td></tr>)}</tbody></table></div></div>
}

export default ProgramSettingsPage
