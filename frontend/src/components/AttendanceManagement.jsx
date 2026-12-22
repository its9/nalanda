// React UI for attendance management; owns the view interactions and calls shared API helpers as needed.
import { useEffect, useMemo, useState } from 'react'
import { getAttendance, getNominatedAttendance, getNominatedProgramAttendance, getPrograms, saveAttendance } from '../api/dashboardApi'

function getLastAttendanceDate(program) {
  if (!program?.endDate) return null
  const date = new Date(`${program.endDate}T00:00:00Z`)
  if (date.getUTCDay() === 0) date.setUTCDate(date.getUTCDate() - 1)
  return date.toISOString().slice(0, 10)
}

function getAttendanceAvailability(program, date, today) {
  if (!program) return { canMark: false, message: 'Program schedule is unavailable.' }

  const status = String(program.status).toUpperCase()
  if (status === 'CANCELLED' || status === 'CANCELED') {
    return { canMark: false, message: 'This training program is cancelled.' }
  }
  if (status === 'PLANNED') {
    return { canMark: false, message: 'This program is not scheduled yet.' }
  }
  if (status === 'UPCOMING' || status === 'SCHEDULED') {
    return { canMark: false, message: 'Attendance can be marked after the program starts.' }
  }
  const lastAttendanceDate = program.finalAttendanceDate
  if (!program.startDate || !lastAttendanceDate || !Number(program.programDays)) {
    return { canMark: false, message: 'This program does not have a scheduled attendance period.' }
  }
  if (!['ONGOING', 'COMPLETED'].includes(status)) {
    return { canMark: false, message: 'Attendance is available only for ongoing or completed programs.' }
  }
  if (today < lastAttendanceDate) {
    return { canMark: false, message: 'Attendance can be marked only on the final scheduled program day.' }
  }
  if (date !== lastAttendanceDate) {
    return { canMark: false, message: `Attendance can be marked only for the final scheduled program day (${lastAttendanceDate}).` }
  }
  return { canMark: true, message: '' }
}

function AttendanceManagement({ onApiState }) {
  const [programs, setPrograms] = useState([])
  const [records, setRecords] = useState([])
  const [selected, setSelected] = useState(null)
  const [filters, setFilters] = useState({ program: '', status: '' })
  const [employeeNumber, setEmployeeNumber] = useState('')
  const [attendanceDate, setAttendanceDate] = useState(() => new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Kolkata',
  }).format(new Date()))
  const today = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date())
  const [nominated, setNominated] = useState([])
  const [programNominated, setProgramNominated] = useState([])
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')

  async function load() {
    try {
      const [programData, attendanceData] = await Promise.all([getPrograms(), getAttendance()])
      setPrograms((programData.items || []).map((program) => ({
        ...program,
        finalAttendanceDate: getLastAttendanceDate(program),
      })))
      setRecords(attendanceData.items || [])
      onApiState('connected')
    } catch (requestError) {
      setError(requestError.message)
      onApiState('offline')
    }
  }

  useEffect(() => { load() }, [])

  useEffect(() => {
    if (!filters.program) {
      setProgramNominated([])
      return
    }
    setProgramNominated([])
    getNominatedProgramAttendance(filters.program, attendanceDate)
      .then((response) => setProgramNominated(response.items || []))
      .catch((requestError) => setError(requestError.message))
  }, [filters.program, attendanceDate])

  const programById = useMemo(() => new Map(programs.map((program) => [String(program.id), program])), [programs])
  const visible = useMemo(() => records.filter((record) => {
    return (!filters.program || String(record.programId) === filters.program)
      && (!filters.status || String(record.status).toUpperCase() === filters.status)
  }), [records, filters])
  const displayed = filters.program ? programNominated.filter((record) => (
    (!filters.status || String(record.status).toUpperCase() === filters.status)
  )) : visible
  const statsRecords = filters.program ? programNominated : records
  const sessionRecords = filters.program
    ? records.filter((record) => String(record.programId) === filters.program)
    : records

  const stats = useMemo(() => {
    const participants = new Set(statsRecords.map((record) => record.employeeId)).size
    const present = statsRecords.filter((record) => String(record.status).toUpperCase() === 'PRESENT').length
    const absent = statsRecords.filter((record) => String(record.status).toUpperCase() === 'ABSENT').length
    const sessions = new Set(sessionRecords.map((record) => `${record.programId}:${record.date || ''}`)).size
    const total = present + absent
    return { participants, present, absent, sessions, total, percentage: total ? (present / total) * 100 : 0 }
  }, [statsRecords, sessionRecords])
  const chartPrograms = (filters.program
    ? programs.filter((program) => String(program.id) === filters.program)
    : programs).slice(0, 6)
  const filteredProgram = filters.program ? programById.get(filters.program) : null
  const programAttendanceAvailability = getAttendanceAvailability(filteredProgram, attendanceDate, today)
  const showAttendanceActions = Boolean(filters.program && programAttendanceAvailability.canMark)
  const attendanceColumnCount = filters.program ? (showAttendanceActions ? 7 : 6) : 7
  const selectedProgram = selected ? programById.get(String(selected.programId)) : null
  const selectedAttendanceDays = useMemo(() => {
    if (!selected || !selectedProgram?.startDate || !selectedProgram?.endDate) return 0
    return new Set(records
      .filter((record) => String(record.programId) === String(selected.programId)
        && String(record.employeeId) === String(selected.employeeId)
        && String(record.status).toUpperCase() === 'PRESENT'
        && record.date >= selectedProgram.startDate
        && record.date <= selectedProgram.endDate
        && new Date(`${record.date}T00:00:00Z`).getUTCDay() !== 0)
      .map((record) => record.date)).size
  }, [records, selected, selectedProgram])

  async function findEmployee(event) {
    event.preventDefault()
    setError('')
    setMessage('')
    try {
      const result = await getNominatedAttendance(employeeNumber.trim())
      setNominated(result.items || [])
      if (!result.items?.length) setMessage('No nominated program was found for this employee.')
    } catch (requestError) {
      setError(requestError.message)
    }
  }

  async function mark(item, status) {
    const availability = getAttendanceAvailability(programById.get(String(item.programId)), attendanceDate, today)
    if (!availability.canMark) {
      setMessage(availability.message)
      return
    }

    try {
      await saveAttendance({ programId: item.programId, employeeId: item.employeeId, date: attendanceDate, status, remarks: item.remarks || '' })
      setMessage(`${item.employeeName} marked ${status.toLowerCase()}.`)
      await load()
      await findEmployee({ preventDefault() {} })
      if (filters.program) {
        const result = await getNominatedProgramAttendance(filters.program, attendanceDate)
        setProgramNominated(result.items || [])
      }
    } catch (requestError) {
      setError(requestError.message)
    }
  }

  function resetFilters() {
    setFilters({ program: '', status: '' })
  }

  return <section className="attendance-page">
    <div className="page-heading"><div><div className="section-kicker">▣</div><h2>Attendance Management</h2><p>Mark, view and analyze attendance for all training programs</p></div><div className="page-actions"><button type="button" className="action-primary" onClick={() => document.getElementById('attendance-employee')?.focus()}>＋ Mark Attendance</button><button type="button" className="action-secondary">↥ Upload from Excel</button><button type="button" className="action-secondary">▣ Export</button></div></div>
    {error && <p className="settings-feedback error-message">{error}</p>}{message && <p className="settings-feedback">{message}</p>}
    <div className="attendance-stat-grid attendance-stat-grid-five"><AttendanceStat label="Total Participants" value={stats.participants.toLocaleString()} note={filters.program ? 'for selected program and date' : 'across all programs'} tone="blue" /><AttendanceStat label="Present" value={stats.present.toLocaleString()} note={`${stats.total ? ((stats.present / stats.total) * 100).toFixed(1) : '0.0'}%`} tone="green" /><AttendanceStat label="Absent" value={stats.absent.toLocaleString()} note={`${stats.total ? ((stats.absent / stats.total) * 100).toFixed(1) : '0.0'}%`} tone="red" /><AttendanceStat label="Total Sessions" value={stats.sessions} note={filters.program ? 'for selected program' : 'across all programs'} tone="blue" /><AttendanceStat label="Average Attendance" value={`${stats.percentage.toFixed(1)}%`} note={filters.program ? 'for selected program and date' : 'across all programs'} tone="green" /></div>
    <div className="attendance-filters panel">
      <label>Program<select value={filters.program} onChange={(event) => { const programId = event.target.value; setFilters({ ...filters, program: programId }); const finalDate = programById.get(programId)?.finalAttendanceDate; if (finalDate) setAttendanceDate(finalDate) }}><option value="">All Programs</option>{programs.map((program) => <option key={program.id} value={program.id}>{program.name}</option>)}</select></label>
      <label>Attendance Date<input type="date" value={attendanceDate} onChange={(event) => setAttendanceDate(event.target.value)} disabled={Boolean(filters.program)} required /></label>
      <label>Attendance Status<select value={filters.status} onChange={(event) => setFilters({ ...filters, status: event.target.value })}><option value="">All</option><option value="PRESENT">Present</option><option value="ABSENT">Absent</option></select></label>
      <button type="button" className="filter-apply">Apply</button>
      <button type="button" className="filter-reset" onClick={resetFilters}>Reset</button>
    </div>
    {filters.program && !programAttendanceAvailability.canMark && <p className="settings-feedback">{programAttendanceAvailability.message}</p>}
    <div className="attendance-content-grid">
      <div className="panel attendance-records-panel">
        <div className="panel-title"><span className="panel-label">▣ {filters.program ? 'Nominated Employees' : 'Attendance Records'}</span><span className="result-count">Showing {displayed.length} entries</span></div>
        <div className="employee-table-wrap">
          <table className="employee-table attendance-table">
            <thead><tr><th>□</th><th>#</th>{!filters.program && <th>Program Name</th>}<th>Employee ID</th><th>Employee Name</th><th>Status</th><th>Remarks</th>{showAttendanceActions && <th>Actions</th>}</tr></thead>
            <tbody>
              {displayed.map((record, index) => <tr key={`${record.id}-${record.employeeId}`} onClick={() => setSelected(record)}>
                <td>□</td><td>{index + 1}</td>{!filters.program && <td>{record.programName || programById.get(String(record.programId))?.name || '-'}</td>}
                <td>{record.employeeNumber || record.employeeId}</td>
                <td><a className="attendance-employee-link" href={`?employeeId=${encodeURIComponent(record.employeeNumber || record.employeeId)}`} target="_blank" rel="noopener noreferrer" onClick={(event) => event.stopPropagation()}>{record.employeeName || '-'}</a></td>
                <td><span className={`attendance-badge ${String(record.status).toLowerCase()}`}>{record.status}</span></td><td>{record.remarks || '-'}</td>
                {showAttendanceActions && <td><button type="button" className="attendance-present" onClick={(event) => { event.stopPropagation(); mark({ ...record, date: attendanceDate }, 'PRESENT') }}>Present</button><button type="button" className="attendance-absent" onClick={(event) => { event.stopPropagation(); mark({ ...record, date: attendanceDate }, 'ABSENT') }}>Absent</button></td>}
              </tr>)}
              {!displayed.length && <tr><td colSpan={attendanceColumnCount} className="empty-table">{filters.program ? 'No nominated employees found for this program.' : 'No attendance records found in the database.'}</td></tr>}
            </tbody>
          </table>
        </div>
      </div>
      <aside className="panel attendance-session-panel">
        <div className="panel-title"><span className="panel-label">▣ Employee Attendance</span>{selected && <button type="button" className="close-detail" onClick={() => setSelected(null)}>×</button>}</div>
        {selected ? <dl className="detail-fields">{!filters.program && <><dt>Program Name</dt><dd>{selected.programName || '-'}</dd></>}<dt>Employee</dt><dd>{selected.employeeName || '-'}</dd><dt>Days Attended</dt><dd>{selectedProgram?.programDays ? `${selectedAttendanceDays} / ${selectedProgram.programDays} days` : 'Program schedule unavailable'}</dd><dt>Status</dt><dd><span className={`attendance-badge ${String(selected.status).toLowerCase()}`}>{selected.status}</span></dd><dt>Remarks</dt><dd>{selected.remarks || '-'}</dd></dl> : <p className="empty-table">Select an employee to view attendance days.</p>}
      </aside>
    </div>
    <div className="attendance-lower-grid"><div className="panel attendance-chart-panel"><div className="panel-title"><span className="panel-label">▣ Attendance by Program</span></div>{chartPrograms.map((program) => { const rows = records.filter((record) => String(record.programId) === String(program.id)); const present = rows.filter((record) => String(record.status).toUpperCase() === 'PRESENT').length; const percent = rows.length ? Math.round((present / rows.length) * 100) : 0; return <div className="attendance-program-bar" key={program.id}><span>{program.name}</span><i><b style={{ width: `${percent}%` }} /></i><strong>{percent}%</strong></div> })}{!chartPrograms.length && <p className="empty-table">No programs found.</p>}</div><div className="panel attendance-update-panel"><div className="panel-title"><span className="panel-label">▣ Quick Mark Attendance</span></div><form onSubmit={findEmployee}><label>Employee ID<input id="attendance-employee" value={employeeNumber} onChange={(event) => setEmployeeNumber(event.target.value)} placeholder="Employee ID" required /></label><button type="submit" className="action-primary">Find Nominated Programs</button></form>{nominated.map((item) => { const availability = getAttendanceAvailability(programById.get(String(item.programId)), attendanceDate, today); return <div className="attendance-nomination" key={`${item.programId}-${item.employeeId}`}><strong>{item.programName}</strong><span>{item.employeeName} · {item.employeeNumber}</span>{availability.canMark ? <div><button type="button" className="attendance-present" onClick={() => mark(item, 'PRESENT')}>Present</button><button type="button" className="attendance-absent" onClick={() => mark(item, 'ABSENT')}>Absent</button></div> : <small className="attendance-availability-note">{availability.message}</small>}</div> })}</div></div>
  </section>
}

function AttendanceStat({ label, value, note, tone }) {
  return <div className={`attendance-stat-card ${tone}`}><span className="attendance-stat-icon">●</span><div><span>{label}</span><strong>{value}</strong><small>{note}</small></div></div>
}

export default AttendanceManagement
