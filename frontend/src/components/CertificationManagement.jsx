import { useEffect, useState } from 'react'
import { getCertificationDetails } from '../api/dashboardApi'

function CertificationManagement({ onApiState }) {
  const [details, setDetails] = useState(null)
  const [selectedProgramId, setSelectedProgramId] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    getCertificationDetails()
      .then((response) => {
        setDetails(response)
        setSelectedProgramId(response.programs?.[0]?.certificationName || '')
        onApiState('connected')
      })
      .catch((requestError) => {
        setError(requestError.message || 'Unable to load certification records.')
        onApiState('offline')
      })
      .finally(() => setLoading(false))
  }, [onApiState])

  const programs = details?.programs || []
  const selectedProgram = programs.find((program) => program.certificationName === selectedProgramId)
  const totalProgramAwards = programs.reduce((total, program) => total + program.certifiedCount, 0)

  return (
    <section className="certification-page">
      <div className="page-heading certification-page-heading">
        <div>
          <div className="section-kicker">🏅</div>
          <h2>Certification</h2>
          <p>Completed certification programs and certified employees</p>
        </div>
      </div>

      <div className="certification-page-summary">
        <article className="panel certification-page-stat">
          <span>Unique certified employees</span>
          <strong>{details ? details.totalCertifiedEmployees : '—'}</strong>
        </article>
        <article className="panel certification-page-stat">
          <span>Certification programs</span>
          <strong>{details ? programs.length : '—'}</strong>
        </article>
        <article className="panel certification-page-stat">
          <span>Program certifications</span>
          <strong>{details ? totalProgramAwards : '—'}</strong>
        </article>
      </div>

      {loading && <p className="certification-page-message" role="status">Loading certification records...</p>}
      {error && <p className="certification-page-message error" role="alert">{error}</p>}
      {details && !loading && (
        programs.length ? (
          <>
            <section className="panel certification-page-selection">
              <label>
                <span>Select certification</span>
                <select
                  value={selectedProgramId}
                  onChange={(event) => setSelectedProgramId(event.target.value)}
                >
                  {programs.map((program) => (
                    <option key={program.certificationName} value={program.certificationName}>
                      {program.certificationName}
                    </option>
                  ))}
                </select>
              </label>
            </section>

            {selectedProgram && (
              <section className="panel certification-page-employees">
                <div className="panel-title">
                  <div>
                    <h3>{selectedProgram.certificationName}</h3>
                    <p>Certified employees across all batches</p>
                  </div>
                  <span>{selectedProgram.certifiedCount} certified</span>
                </div>
                <div className="employee-table-wrap">
                  <table className="employee-table certification-page-table">
                    <thead>
                      <tr>
                        <th>Employee ID</th>
                        <th>Employee name</th>
                        <th>SBU</th>
                        <th>Unit</th>
                        <th>Year certified</th>
                      </tr>
                    </thead>
                    <tbody>
                      {selectedProgram.employees.map((employee) => (
                        <tr key={employee.employeeId}>
                          <td>{employee.employeeId}</td>
                          <td>{employee.employeeName}</td>
                          <td>{employee.sbu || '—'}</td>
                          <td>{employee.unit || '—'}</td>
                          <td>{employee.yearsCertified?.length ? employee.yearsCertified.join(', ') : '—'}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </section>
            )}
          </>
        ) : <p className="certification-page-message">No employees are recorded as certified in completed certification programs.</p>
      )}
    </section>
  )
}

export default CertificationManagement
