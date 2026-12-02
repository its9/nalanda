// Admin view for adding departments and assigning each one to a Unit.
import { useEffect, useState } from 'react'
import { createDepartment, getDepartments, getEmployeeOptions, updateDepartment } from '../api/dashboardApi'

function DepartmentsManagement({ onApiState }) {
  const [units, setUnits] = useState([])
  const [departments, setDepartments] = useState([])
  const [form, setForm] = useState({ name: '', unitCode: '', description: '' })
  const [filters, setFilters] = useState({ unitCode: '', status: '', search: '' })
  const [editingDepartment, setEditingDepartment] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')

  const departmentUnits = [...new Map(departments.map((department) => [
    department.unitCode,
    department.unitName,
  ]))]
  const departmentStatuses = [...new Set(departments.map((department) => department.status))]
  const searchTerm = filters.search.trim().toLowerCase()
  const filteredDepartments = departments.filter((department) => (
    (!filters.unitCode || department.unitCode === filters.unitCode)
    && (!filters.status || department.status === filters.status)
    && (!searchTerm || [
      department.name,
      department.code,
      department.unitName,
      department.description,
    ].some((value) => String(value || '').toLowerCase().includes(searchTerm)))
  ))

  useEffect(() => {
    let active = true
    Promise.all([getEmployeeOptions(), getDepartments()])
      .then(([options, response]) => {
        if (!active) return
        setUnits(options.units || [])
        setDepartments(response.items || [])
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

  async function submitDepartment(event) {
    event.preventDefault()
    setError('')
    setSuccess('')
    try {
      const department = editingDepartment
        ? await updateDepartment(editingDepartment.id, form)
        : await createDepartment(form)
      setDepartments((current) => (editingDepartment
        ? current.map((item) => item.id === department.id ? department : item)
        : [...current, department])
        .sort((first, second) => first.unitName.localeCompare(second.unitName)
          || first.name.localeCompare(second.name)))
      setSuccess(`${department.name} was ${editingDepartment ? 'updated' : 'added'} under ${department.unitName}.`)
      setForm({ name: '', unitCode: '', description: '' })
      setEditingDepartment(null)
      onApiState('connected')
    } catch (requestError) {
      setError(requestError.message)
    }
  }

  function editDepartment(department) {
    setEditingDepartment(department)
    setForm({
      name: department.name,
      unitCode: department.unitCode,
      description: department.description || '',
    })
    setError('')
    setSuccess('')
  }

  function cancelEdit() {
    setEditingDepartment(null)
    setForm({ name: '', unitCode: '', description: '' })
    setError('')
    setSuccess('')
  }

  return (
    <section className="employee-page">
      <div className="page-heading">
        <div>
          <div className="section-kicker">▣</div>
          <h2>Department Management</h2>
          <p>Add departments and select the Unit each department belongs to.</p>
        </div>
      </div>

      <form className="panel departments-form" onSubmit={submitDepartment}>
        <div className="panel-title"><span className="panel-label">{editingDepartment ? 'Edit Department' : 'Add Department'}</span></div>
        <div className="departments-form-fields">
          <label>
            <span>Department Name <span className="required-mark" aria-hidden="true">*</span></span>
            <input
              required
              maxLength={100}
              value={form.name}
              onChange={(event) => setForm({ ...form, name: event.target.value })}
            />
          </label>
          <label>
            <span>Unit <span className="required-mark" aria-hidden="true">*</span></span>
            <select
              required
              value={form.unitCode}
              onChange={(event) => setForm({ ...form, unitCode: event.target.value })}
            >
              <option value="">Select Unit</option>
              {units.map((unit) => <option key={unit.code} value={unit.code}>{unit.name}</option>)}
            </select>
          </label>
          <label>
            <span>Description</span>
            <input
              value={form.description}
              onChange={(event) => setForm({ ...form, description: event.target.value })}
            />
          </label>
          <div className="departments-form-actions">
            <button type="submit" className="action-primary" disabled={!units.length}>
              {editingDepartment ? 'Save Changes' : 'Add Department'}
            </button>
            {editingDepartment && (
              <button type="button" className="action-secondary" onClick={cancelEdit}>Cancel</button>
            )}
          </div>
        </div>
        {error && <p className="form-error" role="alert">{error}</p>}
        {success && <p className="form-success" role="status">{success}</p>}
      </form>

      <div className="panel resource-table-panel departments-list">
        <div className="panel-title">
          <span className="panel-label">Departments</span>
          <strong>
            {filteredDepartments.length}
            {filteredDepartments.length !== departments.length ? ` / ${departments.length}` : ''}
          </strong>
        </div>
        {error && !departments.length && <p className="empty-table" role="alert">{error}</p>}
        {loading && <p className="empty-table">Loading departments...</p>}
        {!loading && !error && !departments.length && <p className="empty-table">No departments found.</p>}
        {!!departments.length && (
          <>
            <div className="employee-filters departments-filters">
              <label>
                Unit
                <select
                  value={filters.unitCode}
                  onChange={(event) => setFilters({ ...filters, unitCode: event.target.value })}
                >
                  <option value="">All Units</option>
                  {departmentUnits.map(([code, name]) => <option key={code} value={code}>{name}</option>)}
                </select>
              </label>
              <label>
                Status
                <select
                  value={filters.status}
                  onChange={(event) => setFilters({ ...filters, status: event.target.value })}
                >
                  <option value="">All Status</option>
                  {departmentStatuses.map((status) => <option key={status} value={status}>{status}</option>)}
                </select>
              </label>
              <input
                className="employee-search"
                type="search"
                placeholder="Search name, code, Unit, or description..."
                aria-label="Search departments"
                value={filters.search}
                onChange={(event) => setFilters({ ...filters, search: event.target.value })}
              />
              <button
                type="button"
                className="filter-reset"
                onClick={() => setFilters({ unitCode: '', status: '', search: '' })}
              >
                Reset
              </button>
            </div>
            {filteredDepartments.length ? (
              <div className="employee-table-wrap">
                <table className="employee-table">
                  <thead><tr><th>Department</th><th>Code</th><th>Unit</th><th>Status</th><th>Actions</th></tr></thead>
                  <tbody>
                    {filteredDepartments.map((department) => (
                      <tr key={department.id}>
                        <td>{department.name}</td>
                        <td>{department.code}</td>
                        <td>{department.unitName}</td>
                        <td>{department.status}</td>
                        <td>
                          <button
                            type="button"
                            className="action-secondary"
                            aria-label={`Edit ${department.name}`}
                            onClick={() => editDepartment(department)}
                          >
                            Edit
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <p className="empty-table">No departments match these filters.</p>
            )}
          </>
        )}
      </div>
    </section>
  )
}

export default DepartmentsManagement
