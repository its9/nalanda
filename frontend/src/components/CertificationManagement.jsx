import { useEffect, useRef, useState } from 'react'
import {
  createProgramCertification,
  exportCertificationRecords,
  exportCertificationTemplate,
  getCertificationDetails,
  importCertificationRecords,
} from '../api/dashboardApi'

function certificationTimestamp(date) {
  const timestamp = Date.parse(date || '')
  return Number.isNaN(timestamp) ? 0 : timestamp
}

function CertificationManagement({ onApiState, onNavigateToPrograms }) {
  const [details, setDetails] = useState(null)
  const [selectedProgramId, setSelectedProgramId] = useState('')
  const [programFilter, setProgramFilter] = useState('')
  const [fileFormat, setFileFormat] = useState('xlsx')
  const [fileOperationBusy, setFileOperationBusy] = useState(false)
  const [fileOperationMessage, setFileOperationMessage] = useState('')
  const [fileOperationError, setFileOperationError] = useState('')
  const importInput = useRef(null)
  const [showAddEmployee, setShowAddEmployee] = useState(false)
  const [employeeId, setEmployeeId] = useState('')
  const [employeeName, setEmployeeName] = useState('')
  const [savingCertification, setSavingCertification] = useState(false)
  const [certificationMessage, setCertificationMessage] = useState('')
  const [certificationError, setCertificationError] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    getCertificationDetails()
      .then((response) => {
        setDetails(response)
        setSelectedProgramId(response.programs?.[0]?.programId?.toString() || '')
        onApiState('connected')
      })
      .catch((requestError) => {
        setError(requestError.message || 'Unable to load certification records.')
        onApiState('offline')
      })
      .finally(() => setLoading(false))
  }, [onApiState])

  const programs = details?.programs || []
  const filteredPrograms = programFilter
    ? programs.filter((program) => program.programId.toString() === programFilter)
    : programs
  const selectedProgram = programs.find((program) => program.programId.toString() === selectedProgramId)
  const totalProgramAwards = programs.reduce((total, program) => total + program.certifiedCount, 0)
  const recentEmployeeIds = new Set()
  const recentCertifiedEmployees = programs
    .flatMap((program) => program.employees.map((employee) => ({ ...employee, programName: program.certificationName })))
    .sort((left, right) => certificationTimestamp(right.lastCertifiedDate) - certificationTimestamp(left.lastCertifiedDate))
    .filter((employee) => {
      const employeeKey = String(employee.employeeId || employee.employeeName || '')
      if (!employeeKey) return true
      if (recentEmployeeIds.has(employeeKey)) return false
      recentEmployeeIds.add(employeeKey)
      return true
    })
    .slice(0, 5)

  async function addCertifiedEmployee(event) {
    event.preventDefault()
    if (!selectedProgram || savingCertification) return

    setSavingCertification(true)
    setCertificationMessage('')
    setCertificationError('')
    let saved = false
    try {
      await createProgramCertification(selectedProgram.programId, { employeeId, employeeName })
      saved = true
      setEmployeeId('')
      setEmployeeName('')
      const updatedDetails = await getCertificationDetails()
      setDetails(updatedDetails)
      setSelectedProgramId(selectedProgram.programId.toString())
      setCertificationMessage('Certified employee added.')
      setShowAddEmployee(false)
    } catch (requestError) {
      const message = requestError.message || 'Unable to add this certified employee.'
      setCertificationError(saved
        ? `Saved, but the certification list could not be refreshed: ${message}`
        : message)
    } finally {
      setSavingCertification(false)
    }
  }

  async function handleImport(event) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file || fileOperationBusy) return

    setFileOperationBusy(true)
    setFileOperationMessage('Importing certification records...')
    setFileOperationError('')
    let imported = false
    try {
      const result = await importCertificationRecords(file)
      imported = true
      const updatedDetails = await getCertificationDetails()
      setDetails(updatedDetails)
      setFileOperationMessage(result.message)
      onApiState('connected')
    } catch (requestError) {
      setFileOperationMessage('')
      setFileOperationError(imported
        ? `Import completed, but certification records could not be refreshed: ${requestError.message}`
        : requestError.message || 'Unable to import certification records.')
    } finally {
      setFileOperationBusy(false)
    }
  }

  async function handleExport(format) {
    if (fileOperationBusy) return

    setFileOperationBusy(true)
    setFileOperationMessage('')
    setFileOperationError('')
    try {
      await exportCertificationRecords(format)
      setFileOperationMessage(`Certification records exported as ${format.toUpperCase()}.`)
    } catch (requestError) {
      setFileOperationError(requestError.message || 'Unable to export certification records.')
    } finally {
      setFileOperationBusy(false)
    }
  }

  async function handleTemplateDownload(format) {
    if (fileOperationBusy) return

    setFileOperationBusy(true)
    setFileOperationMessage('')
    setFileOperationError('')
    try {
      await exportCertificationTemplate(format)
      setFileOperationMessage(`${format.toUpperCase()} import template downloaded.`)
    } catch (requestError) {
      setFileOperationError(requestError.message || 'Unable to download the certification template.')
    } finally {
      setFileOperationBusy(false)
    }
  }

  return (
    <section className="certification-page">
      <div className="page-heading certification-page-heading">
        <div>
          <div className="section-kicker">🏅</div>
          <h2>Certification</h2>
          <p>Certification programs and employee certification counts</p>
        </div>
        <div className="certification-page-top-actions">
          <label className="certification-program-filter">
            Certificate
            <select
              value={programFilter}
              disabled={!programs.length}
              onChange={(event) => {
                setProgramFilter(event.target.value)
                if (event.target.value) setSelectedProgramId(event.target.value)
              }}
            >
              <option value="">All certificates</option>
              {programs.map((program) => (
                <option key={program.programId} value={program.programId.toString()}>
                  {program.certificationName}
                </option>
              ))}
            </select>
          </label>
          <label className="certification-program-filter certification-file-format">
            File format
            <select value={fileFormat} onChange={(event) => setFileFormat(event.target.value)}>
              <option value="xlsx">Excel (.xlsx)</option>
              <option value="csv">CSV (.csv)</option>
            </select>
          </label>
          <input
            ref={importInput}
            type="file"
            accept=".csv,.xls,.xlsx"
            hidden
            onChange={handleImport}
          />
          <button
            type="button"
            className="action-secondary"
            disabled={fileOperationBusy || savingCertification}
            onClick={() => importInput.current?.click()}
          >
            Import CSV/Excel
          </button>
          <button
            type="button"
            className="action-secondary"
            disabled={fileOperationBusy || savingCertification}
            onClick={() => handleExport(fileFormat)}
          >
            Export All
          </button>
          <button
            type="button"
            className="action-secondary"
            disabled={fileOperationBusy}
            onClick={() => handleTemplateDownload(fileFormat)}
          >
            Download Template
          </button>
        </div>
      </div>

      <p className="certification-file-help">
        Required columns: programName (matches the blue program name) and employeeId. Name and date columns are ignored. Imports add or update listed rows without deleting omitted records.
      </p>
      {fileOperationMessage && <p className="certification-page-message" role="status">{fileOperationMessage}</p>}
      {fileOperationError && <p className="certification-page-message error" role="alert">{fileOperationError}</p>}

      <div className="certification-page-summary">
        <article className="panel certification-page-stat">
          <span>Certified in the last 30 days</span>
          <strong>{details ? details.recentlyCertifiedEmployees : '—'}</strong>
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
            <section className="panel certification-page-recent">
              <div className="panel-title">
                <h3>Recently certified employees</h3>
                <span>Latest {recentCertifiedEmployees.length}</span>
              </div>
              {recentCertifiedEmployees.length ? (
                <div className="certification-employee-marquee" aria-label="Latest certified employees, moving horizontally">
                  <div className="certification-employee-marquee-track">
                    {Array.from({ length: 20 }, (_, index) => index).map((copy) => (
                      <div
                        key={copy}
                        className="certification-employee-marquee-group"
                        aria-hidden={copy > 0 || undefined}
                      >
                        {recentCertifiedEmployees.map((employee) => (
                          <article className="certification-recent-employee-card" key={`${employee.employeeId}-${employee.programName}`}>
                            <strong>{employee.employeeName || employee.employeeId}</strong>
                            <span>Employee ID: {employee.employeeId}</span>
                            <span className="certification-recent-program">{employee.programName}</span>
                            <time dateTime={employee.lastCertifiedDate || undefined}>
                              {employee.lastCertifiedDate || 'Date unavailable'}
                            </time>
                          </article>
                        ))}
                      </div>
                    ))}
                  </div>
                </div>
              ) : (
                <p className="certification-page-message">No certified employees are available yet.</p>
              )}
            </section>

            <section className="panel certification-page-programs">
              <div className="panel-title">
                <h3>Certification programs</h3>
                <span>{filteredPrograms.length} of {programs.length} programs</span>
              </div>
              <div className="certification-program-cards">
                {filteredPrograms.map((program) => (
                  <button
                    key={program.programId}
                    type="button"
                    className="certification-program-card"
                    aria-pressed={programFilter === program.programId.toString()}
                    onClick={() => {
                      setSelectedProgramId(program.programId.toString())
                      setProgramFilter(program.programId.toString())
                    }}
                  >
                    <span className="certification-program-card-name">{program.certificationName}</span>
                    <span className="certification-program-card-count">
                      <strong>{program.certifiedCount}</strong> certified
                    </span>
                  </button>
                ))}
              </div>
            </section>

            {certificationMessage && <p className="certification-page-message" role="status">{certificationMessage}</p>}
            {programFilter && selectedProgram && (
              <section className="panel certification-page-employees">
                <div className="panel-title">
                  <div>
                    <h3>{selectedProgram.certificationName}</h3>
                    <p>Employees certified in this completed program</p>
                  </div>
                  <div className="certification-page-employee-actions">
                    <span>{selectedProgram.certifiedCount} certified · {selectedProgram.recentlyCertifiedCount} in the last 30 days</span>
                    <button
                      type="button"
                      className="action-primary"
                      disabled={fileOperationBusy || savingCertification}
                      onClick={() => {
                        setCertificationError('')
                        setCertificationMessage('')
                        setShowAddEmployee(true)
                      }}
                    >
                      Add certified employee
                    </button>
                  </div>
                </div>
                <div className="employee-table-wrap">
                  <table className="employee-table certification-page-table">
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
                      {selectedProgram.employees.map((employee) => (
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
                      {!selectedProgram.employees.length && (
                        <tr><td colSpan="10">No certified employees are recorded for this program.</td></tr>
                      )}
                    </tbody>
                  </table>
                </div>
              </section>
            )}

            {showAddEmployee && selectedProgram && (
              <div className="certification-add-dialog-backdrop">
                <section
                  className="certification-add-dialog"
                  role="dialog"
                  aria-modal="true"
                  aria-labelledby="certification-add-dialog-title"
                >
                  <header>
                    <h3 id="certification-add-dialog-title">Add employee to {selectedProgram.certificationName}</h3>
                    <button
                      type="button"
                      aria-label="Close add employee dialog"
                      disabled={savingCertification}
                      onClick={() => setShowAddEmployee(false)}
                    >
                      ×
                    </button>
                  </header>
                  <form className="certification-add-form certification-add-form-popup" onSubmit={addCertifiedEmployee}>
                    <label>
                      Employee ID
                      <input
                        type="text"
                        inputMode="numeric"
                        pattern="[0-9]{1,20}"
                        maxLength={20}
                        required
                        value={employeeId}
                        onChange={(event) => setEmployeeId(event.target.value)}
                      />
                    </label>
                    <label>
                      Employee name (optional)
                      <input
                        type="text"
                        maxLength={200}
                        value={employeeName}
                        onChange={(event) => setEmployeeName(event.target.value)}
                      />
                    </label>
                    <p>If the ID matches an employee record, that employee name is displayed. Otherwise, the name is optional.</p>
                    {certificationError && <p className="certification-add-error" role="alert">{certificationError}</p>}
                    <button type="submit" className="action-primary" disabled={savingCertification}>
                      {savingCertification ? 'Saving...' : 'Add certified employee'}
                    </button>
                  </form>
                </section>
              </div>
            )}
          </>
        ) : (
          <div className="certification-page-empty">
            <p className="certification-page-message">No Programs are linked to a Training Master record with Program Type “Certification”. Create or edit a Program and select the Certification Training Master to list it here.</p>
            <button type="button" className="action-primary" onClick={onNavigateToPrograms}>Open Programs</button>
          </div>
        )
      )}
    </section>
  )
}

export default CertificationManagement
