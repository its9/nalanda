import { useEffect, useState } from 'react'
import { getEmployees } from '../api/dashboardApi'

function DesignationEmployeesPage({ designation }) {
  const [employees, setEmployees] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true
    getEmployees()
      .then((response) => {
        if (!active) return
        const items = response.items || []
        setEmployees(items.filter((employee) => (
          (employee.designation?.trim() || 'Unassigned').toLocaleLowerCase()
            === designation.toLocaleLowerCase()
        )))
      })
      .catch((requestError) => {
        if (active) setError(requestError.message)
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => { active = false }
  }, [designation])

  return (
    <main className="designation-page">
      <header className="designation-page-header">
        <div>
          <p>Employees by Designation</p>
          <h1>{designation}</h1>
          {!loading && !error && <span>{employees.length} employee{employees.length === 1 ? '' : 's'}</span>}
        </div>
        <a href={window.location.pathname}>Open Employee Management</a>
      </header>
      {error && <p className="form-error" role="alert">{error}</p>}
      {loading ? <p className="empty-chart">Loading employees...</p> : !error && (
        <div className="panel designation-page-table">
          <div className="employee-table-wrap">
            <table className="employee-table">
              <thead><tr><th>Employee ID</th><th>Name</th><th>BEL Email</th></tr></thead>
              <tbody>
                {employees.length ? employees.map((employee) => (
                  <tr key={employee.employeeId}>
                    <td>{employee.employeeId}</td>
                    <td>{employee.name}</td>
                    <td>{employee.belEmail || employee.email || '-'}</td>
                  </tr>
                )) : <tr><td colSpan="3" className="empty-table">No employees in this designation.</td></tr>}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </main>
  )
}

export default DesignationEmployeesPage
