import { useEffect, useState } from 'react'
import { getPrograms, getResource } from '../api/dashboardApi'

function formatNumber(value, digits = 0) {
  const number = Number(value)
  return Number.isFinite(number) ? number.toLocaleString(undefined, { maximumFractionDigits: digits }) : '0'
}

function formatTestScore(marks, totalMarks, percentage) {
  if (marks == null) return '—'
  const score = totalMarks == null ? String(marks) : `${marks} / ${totalMarks}`
  return percentage == null ? score : `${score} (${formatNumber(percentage, 1)}%)`
}

function getTestPercentage(employee, prefix) {
  const percentage = employee[`${prefix}Percentage`]
  if (percentage != null) return Number(percentage)
  const marks = employee[`${prefix}Marks`]
  const totalMarks = employee[`${prefix}TotalMarks`]
  return marks != null && Number(totalMarks) > 0 ? (Number(marks) / Number(totalMarks)) * 100 : null
}

function averageTestPercentage(employees, prefix) {
  const scores = employees
    .map((employee) => getTestPercentage(employee, prefix))
    .filter((score) => score != null && Number.isFinite(score))
  return scores.length ? scores.reduce((sum, score) => sum + score, 0) / scores.length : null
}

function percentWidth(value) {
  return `${Math.min(100, Math.max(0, Number(value) || 0))}%`
}

function ReportsManagement({ onApiState }) {
  const [programs, setPrograms] = useState([])
  const [selectedProgramId, setSelectedProgramId] = useState('')
  const [report, setReport] = useState(null)
  const [loadingPrograms, setLoadingPrograms] = useState(true)
  const [loadingReport, setLoadingReport] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    getPrograms()
      .then((response) => {
        const items = response.items || []
        setPrograms(items)
        if (items.length) setSelectedProgramId(String(items[0].id))
        onApiState('connected')
      })
      .catch((requestError) => {
        setError(requestError.message || 'Unable to load programs.')
        onApiState('offline')
      })
      .finally(() => setLoadingPrograms(false))
  }, [onApiState])

  useEffect(() => {
    let active = true
    if (!selectedProgramId) {
      setReport(null)
      return () => {
        active = false
      }
    }

    setLoadingReport(true)
    setError('')
    getResource(`/reports/program/${encodeURIComponent(selectedProgramId)}`)
      .then((response) => {
        if (!active) return
        setReport(response)
        onApiState('connected')
      })
      .catch((requestError) => {
        if (!active) return
        setReport(null)
        setError(requestError.message || 'Unable to load this program report.')
        onApiState('offline')
      })
      .finally(() => {
        if (active) setLoadingReport(false)
      })

    return () => {
      active = false
    }
  }, [selectedProgramId, onApiState])

  const totals = report?.totals || {}
  const rows = report?.rows || []
  const faculty = totals.faculty || []
  const attendedCount = Number(totals.present) || 0
  const absentCount = Number(totals.absent) || 0
  const attendanceTotal = attendedCount + absentCount
  const attendedPercentage = attendanceTotal ? (attendedCount / attendanceTotal) * 100 : 0
  const preTestAverage = averageTestPercentage(rows, 'preTest')
  const postTestAverage = averageTestPercentage(rows, 'postTest')
  const feedbackAverage = totals.averageFeedbackRating == null ? null : Number(totals.averageFeedbackRating)

  return (
    <section className="reports-page">
      <div className="page-heading reports-heading">
        <div>
          <div className="section-kicker">▣</div>
          <h2>Program-wise Report</h2>
          <p>Attendance, feedback, faculty, and employee test results</p>
        </div>
        <label className="report-program-select">
          <span>Select program</span>
          <select
            value={selectedProgramId}
            onChange={(event) => setSelectedProgramId(event.target.value)}
            disabled={loadingPrograms || !programs.length}
          >
            {!programs.length && <option value="">No programs available</option>}
            {programs.map((program) => (
              <option key={program.id} value={program.id}>
                {program.name}{program.code ? ` (${program.code})` : ''}
              </option>
            ))}
          </select>
        </label>
      </div>

      {error && <p className="report-message report-error" role="alert">{error}</p>}
      {loadingPrograms && <p className="report-message" role="status">Loading programs...</p>}
      {!loadingPrograms && !programs.length && !error && (
        <p className="report-message">No programs are available to report.</p>
      )}
      {loadingReport && <p className="report-message" role="status">Loading program report...</p>}

      {report && !loadingReport && (
        <>
          <div className="program-report-stat-grid">
            <article className="panel program-report-stat">
              <span>Nominated</span>
              <strong>{formatNumber(totals.nominated)}</strong>
            </article>
            <article className="panel program-report-stat">
              <span>Attended</span>
              <strong>{formatNumber(totals.present)}</strong>
            </article>
            <article className="panel program-report-stat">
              <span>Absent</span>
              <strong>{formatNumber(totals.absent)}</strong>
            </article>
            <article className="panel program-report-stat">
              <span>Man-days</span>
              <strong>{formatNumber(totals.mandays)}</strong>
            </article>
            <article className="panel program-report-stat">
              <span>Man-hours</span>
              <strong>{formatNumber(totals.trainingHours, 1)}</strong>
            </article>
            <article className="panel program-report-stat">
              <span>Overall feedback</span>
              <strong>{totals.averageFeedbackRating == null ? '—' : `${formatNumber(totals.averageFeedbackRating, 1)} / 5`}</strong>
              <small>{formatNumber(totals.feedbackCount)} responses</small>
            </article>
          </div>

          <div className="program-report-chart-grid">
            <section className="panel program-report-chart">
              <div className="panel-title"><h3>Attendance</h3></div>
              {attendanceTotal ? (
                <div className="program-report-attendance-chart">
                  <div
                    className="program-report-donut"
                    role="img"
                    aria-label={`${attendedCount} attended and ${absentCount} absent`}
                    style={{ background: `conic-gradient(#0878ed ${attendedPercentage}%, #f0ad4e 0)` }}
                  >
                    <span><strong>{formatNumber(attendanceTotal)}</strong><small>nominated</small></span>
                  </div>
                  <div className="program-report-chart-legend">
                    <span><i className="attended" />Attended <b>{formatNumber(attendedCount)}</b></span>
                    <span><i className="absent" />Absent <b>{formatNumber(absentCount)}</b></span>
                  </div>
                </div>
              ) : <p className="report-empty">No attendance data recorded.</p>}
            </section>

            <section className="panel program-report-chart">
              <div className="panel-title"><h3>Average test scores</h3></div>
              <div className="program-report-score-chart">
                {[
                  { label: 'Pre-test', average: preTestAverage, color: 'pre-test' },
                  { label: 'Post-test', average: postTestAverage, color: 'post-test' },
                ].map(({ label, average, color }) => (
                  <div className="program-report-score-row" key={label}>
                    <span>{label}</span>
                    <div className="program-report-score-track">
                      {average != null && <i className={color} style={{ width: percentWidth(average) }} />}
                    </div>
                    <strong>{average == null ? '—' : `${formatNumber(average, 1)}%`}</strong>
                  </div>
                ))}
                <small>Average percentage for employees with recorded test marks</small>
              </div>
            </section>

            <section className="panel program-report-chart">
              <div className="panel-title"><h3>Overall feedback</h3></div>
              {feedbackAverage == null ? (
                <p className="report-empty">No feedback submitted.</p>
              ) : (
                <div className="program-report-feedback-chart">
                  <div className="program-report-score-track">
                    <i style={{ width: percentWidth((feedbackAverage / 5) * 100) }} />
                  </div>
                  <strong>{formatNumber(feedbackAverage, 1)} <small>/ 5</small></strong>
                  <span>{formatNumber(totals.feedbackCount)} responses</span>
                </div>
              )}
            </section>
          </div>

          <section className="panel program-report-faculty">
            <div className="panel-title">
              <h3>Faculty</h3>
              <span>{faculty.length} assigned</span>
            </div>
            {faculty.length ? (
              <div className="program-report-faculty-list">
                {faculty.map((member, index) => (
                  <article className="program-report-faculty-card" key={`${member.name}-${index}`}>
                    <strong>{member.name}</strong>
                    <span>{[member.role, member.designation, member.organization].filter(Boolean).join(' · ') || 'Faculty'}</span>
                  </article>
                ))}
              </div>
            ) : <p className="report-empty">No faculty assigned to this program.</p>}
          </section>

          <section className="panel program-report-employees">
            <div className="panel-title">
              <h3>Employee details</h3>
              <span>{rows.length} employees</span>
            </div>
            {rows.length ? (
              <div className="employee-table-wrap">
                <table className="employee-table program-report-table">
                  <thead>
                    <tr>
                      <th>Employee</th>
                      <th>Designation / Unit</th>
                      <th>Attendance</th>
                      <th>Man-days</th>
                      <th>Man-hours</th>
                      <th>Feedback</th>
                      <th>Pre-test</th>
                      <th>Post-test</th>
                    </tr>
                  </thead>
                  <tbody>
                    {rows.map((employee) => (
                      <tr key={employee.employeeId}>
                        <td>
                          <strong>{employee.employeeName}</strong>
                          <small>{employee.employeeId}</small>
                        </td>
                        <td>{[employee.designation, employee.unit].filter(Boolean).join(' · ') || '—'}</td>
                        <td><span className={`program-report-attendance ${String(employee.attendanceStatus).toLowerCase()}`}>{employee.attendanceStatus}</span></td>
                        <td>{formatNumber(employee.mandays)}</td>
                        <td>{formatNumber(employee.manhours, 1)}</td>
                        <td>
                          {employee.feedbackRating == null ? '—' : `${employee.feedbackRating} / 5`}
                          {employee.feedbackComments && <small className="program-report-comment">{employee.feedbackComments}</small>}
                        </td>
                        <td>{formatTestScore(employee.preTestMarks, employee.preTestTotalMarks, employee.preTestPercentage)}</td>
                        <td>{formatTestScore(employee.postTestMarks, employee.postTestTotalMarks, employee.postTestPercentage)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : <p className="report-empty">No nominated employees or test results are recorded for this program.</p>}
          </section>
        </>
      )}
    </section>
  )
}

export default ReportsManagement
