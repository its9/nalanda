// Admin view for adding SBUs and assigning each one to a Unit.
import { useEffect, useMemo, useState } from 'react'
import { createSbu, deleteSbu, getEmployeeOptions, getSbus, updateSbu } from '../api/dashboardApi'
import ConfirmDialog from './ConfirmDialog'

function SbuManagement({ onApiState }) {
  const [units, setUnits] = useState([])
  const [sbus, setSbus] = useState([])
  const [form, setForm] = useState({ code: '', name: '', unitCode: '', description: '', status: 'ACTIVE' })
  const [filters, setFilters] = useState({ unitCode: '', status: '', search: '' })
  const [showForm, setShowForm] = useState(false)
  const [editingSbu, setEditingSbu] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')

  const sbuUnits = useMemo(() => [...new Map(sbus.map((sbu) => [
    sbu.unitCode,
    sbu.unitName,
  ]))], [sbus])
  const sbuStatuses = [...new Set(sbus.map((sbu) => sbu.status))]
  const searchTerm = filters.search.trim().toLowerCase()
  const filteredSbus = sbus.filter((sbu) => (
    (!filters.unitCode || sbu.unitCode === filters.unitCode)
    && (!filters.status || sbu.status === filters.status)
    && (!searchTerm || [
      sbu.name,
      sbu.code,
      sbu.unitName,
      sbu.description,
    ].some((value) => String(value || '').toLowerCase().includes(searchTerm)))
  ))

  useEffect(() => {
    let active = true
    Promise.all([getEmployeeOptions(), getSbus()])
      .then(([options, response]) => {
        if (!active) return
        setUnits(options.units || [])
        setSbus(response.items || [])
        onApiState('connected')
      })
      .catch((requestError) => {
        if (!active) return
        setError(requestError.message)
        onApiState('offline')
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => { active = false }
  }, [onApiState])

  async function submitSbu(event) {
    event.preventDefault()
    setError('')
    setSuccess('')
    try {
      const sbu = editingSbu
        ? await updateSbu(editingSbu.id, form)
        : await createSbu(form)
      setSbus((current) => (editingSbu
        ? current.map((item) => item.id === sbu.id ? sbu : item)
        : [...current, sbu])
        .sort((first, second) => first.unitName.localeCompare(second.unitName)
          || first.name.localeCompare(second.name)))
      setSuccess(`${sbu.name} was ${editingSbu ? 'updated' : 'added'} under ${sbu.unitName}.`)
      cancelEdit()
      onApiState('connected')
    } catch (requestError) {
      setError(requestError.message)
    }
  }

  function editSbu(sbu) {
    setEditingSbu(sbu)
    setForm({
      code: sbu.code,
      name: sbu.name,
      unitCode: sbu.unitCode,
      description: sbu.description || '',
      status: sbu.status || 'ACTIVE',
    })
    setError('')
    setSuccess('')
    setShowForm(true)
  }

  function openCreateForm() {
    setEditingSbu(null)
    setForm({ code: '', name: '', unitCode: '', description: '', status: 'ACTIVE' })
    setError('')
    setSuccess('')
    setShowForm(true)
  }

  function cancelEdit() {
    setEditingSbu(null)
    setForm({ code: '', name: '', unitCode: '', description: '', status: 'ACTIVE' })
    setShowForm(false)
  }

  async function removeSbu() {
    if (!deleteTarget) return
    try {
      await deleteSbu(deleteTarget.id)
      setSbus((current) => current.filter((item) => item.id !== deleteTarget.id))
      setSuccess(`${deleteTarget.name} was deleted.`)
      setDeleteTarget(null)
      if (editingSbu?.id === deleteTarget.id) cancelEdit()
    } catch (requestError) {
      setError(requestError.message)
      setDeleteTarget(null)
    }
  }

  return (
    <section className="employee-page">
      <div className="page-heading">
        <div>
          <div className="section-kicker">◈</div>
          <h2>SBU Management</h2>
          <p>Add SBUs and select the Unit each one belongs to.</p>
        </div>
        <div className="page-actions">
          <button type="button" className="action-primary" onClick={openCreateForm}>＋ Add SBU</button>
        </div>
      </div>

      {error && !showForm && <p className="form-error" role="alert">{error}</p>}
      {success && <p className="form-success" role="status">{success}</p>}

      {showForm && (
        <div className="employee-modal-backdrop" role="presentation">
          <form className="employee-modal master-data-modal" role="dialog" aria-modal="true" aria-labelledby="sbu-form-title" onSubmit={submitSbu}>
            <div className="panel-title">
              <span id="sbu-form-title" className="panel-label">{editingSbu ? 'Edit SBU' : 'Add SBU'}</span>
              <button type="button" className="close-detail" aria-label="Close SBU form" onClick={cancelEdit}>×</button>
            </div>
            <div className="master-data-form-fields">
              <label>
                <span>SBU Name <span className="required-mark" aria-hidden="true">*</span></span>
                <input required maxLength={100} value={form.name} onChange={(event) => setForm({ ...form, name: event.target.value })} />
              </label>
              <label>
                <span>SBU Code <span className="required-mark" aria-hidden="true">*</span></span>
                <input required maxLength={20} value={form.code} onChange={(event) => setForm({ ...form, code: event.target.value.toUpperCase() })} />
              </label>
              <label>
                <span>Unit <span className="required-mark" aria-hidden="true">*</span></span>
                <select required value={form.unitCode} onChange={(event) => setForm({ ...form, unitCode: event.target.value })}>
                  <option value="">Select Unit</option>
                  {units.map((unit) => <option key={unit.code} value={unit.code}>{unit.name}</option>)}
                </select>
              </label>
              <label>
                <span>Description</span>
                <input value={form.description} onChange={(event) => setForm({ ...form, description: event.target.value })} />
              </label>
              <label>
                <span>Status</span>
                <select value={form.status} onChange={(event) => setForm({ ...form, status: event.target.value })}>
                  <option value="ACTIVE">Active</option>
                  <option value="INACTIVE">Inactive</option>
                </select>
              </label>
              <div className="master-data-form-actions">
                <button type="submit" className="action-primary" disabled={!units.length}>
                  {editingSbu ? 'Save Changes' : 'Add SBU'}
                </button>
                <button type="button" className="action-secondary" onClick={cancelEdit}>Cancel</button>
              </div>
            </div>
            {error && <p className="form-error" role="alert">{error}</p>}
          </form>
        </div>
      )}

      <div className="panel resource-table-panel master-data-list">
        <div className="panel-title">
          <span className="panel-label">SBUs</span>
          <strong>{filteredSbus.length}{filteredSbus.length !== sbus.length ? ` / ${sbus.length}` : ''}</strong>
        </div>
        {loading && <p className="empty-table">Loading SBUs...</p>}
        {!loading && !error && !sbus.length && <p className="empty-table">No SBUs found.</p>}
        {!!sbus.length && (
          <>
            <div className="employee-filters master-data-filters">
              <label>
                Unit
                <select value={filters.unitCode} onChange={(event) => setFilters({ ...filters, unitCode: event.target.value })}>
                  <option value="">All Units</option>
                  {sbuUnits.map(([code, name]) => <option key={code} value={code}>{name}</option>)}
                </select>
              </label>
              <label>
                Status
                <select value={filters.status} onChange={(event) => setFilters({ ...filters, status: event.target.value })}>
                  <option value="">All Status</option>
                  {sbuStatuses.map((status) => <option key={status} value={status}>{status}</option>)}
                </select>
              </label>
              <input
                className="employee-search"
                type="search"
                placeholder="Search name, code, Unit, or description..."
                aria-label="Search SBUs"
                value={filters.search}
                onChange={(event) => setFilters({ ...filters, search: event.target.value })}
              />
              <button type="button" className="filter-reset" onClick={() => setFilters({ unitCode: '', status: '', search: '' })}>Reset</button>
            </div>
            {filteredSbus.length ? (
              <div className="employee-table-wrap">
                <table className="employee-table">
                  <thead><tr><th>SBU</th><th>Code</th><th>Unit</th><th>Status</th><th>Actions</th></tr></thead>
                  <tbody>
                    {filteredSbus.map((sbu) => (
                      <tr key={sbu.id}>
                        <td>{sbu.name}</td>
                        <td>{sbu.code}</td>
                        <td>{sbu.unitName}</td>
                        <td>{sbu.status}</td>
                        <td>
                          <button type="button" className="action-secondary" onClick={() => editSbu(sbu)}>Edit</button>
                          <button type="button" className="delete-action" onClick={() => setDeleteTarget(sbu)}>Delete</button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : <p className="empty-table">No SBUs match these filters.</p>}
          </>
        )}
      </div>
      {deleteTarget && (
        <ConfirmDialog
          message={`Delete ${deleteTarget.name}? It cannot be deleted while employees use it.`}
          onCancel={() => setDeleteTarget(null)}
          onConfirm={removeSbu}
        />
      )}
    </section>
  )
}

export default SbuManagement
