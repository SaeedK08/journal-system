import React, { useEffect, useState } from 'react'
import {
  getStoredUser,
  setStoredUser,
  lookupIdentity,
  signup,
  login,
  getPatientDetails,
  getPatientJournal,
  createCondition,
  createNote,
  getInbox,
  getSent,
  getConversation,
  getRecipients,
  sendMessage,
  replyMessage,
  listPatientImages,
  clearImageBlobCache,
  type User,
  type ClinicalIdentity,
  type PatientDetails,
  type PatientJournal,
  type MessageResponse,
  type Recipient,
  type ImageMetadata,
} from './api'
import { PatientImagesSection } from './PatientImagesSection'
import { SearchSection } from './SearchSection'
import './App.css'

// =========================================================
// REUSABLE PRESENTATION COMPONENTS
// =========================================================

// 1. Patient Demographic Profile Card (Shared by Patient and Doctor)
function PatientProfileCard({ details }: { details: PatientDetails }) {
  return (
    <div className="profile-card">
      <h3>👤 Patientuppgifter</h3>
      <div className="profile-grid">
        <div className="profile-item">
          <span className="profile-label">Namn</span>
          <span className="profile-value">{details.firstName} {details.lastName}</span>
        </div>
        <div className="profile-item">
          <span className="profile-label">Personnummer</span>
          <span className="profile-value">{details.personnummer || 'Ej angivet'}</span>
        </div>
        <div className="profile-item">
          <span className="profile-label">Födelsedatum</span>
          <span className="profile-value">{details.birthDate || 'Ej angivet'}</span>
        </div>
        <div className="profile-item">
          <span className="profile-label">Kön</span>
          <span className="profile-value" style={{ textTransform: 'capitalize' }}>
            {details.gender || 'Ej angivet'}
          </span>
        </div>
        <div className="profile-item">
          <span className="profile-label">Telefon</span>
          <span className="profile-value">{details.phone || 'Ej angivet'}</span>
        </div>
        <div className="profile-item">
          <span className="profile-label">Adress</span>
          <span className="profile-value">{details.address || 'Ej angivet'}</span>
        </div>
        <div className="profile-item">
          <span className="profile-label">Civilstånd</span>
          <span className="profile-value">{details.maritalStatus || 'Ej angivet'}</span>
        </div>
        <div className="profile-item">
          <span className="profile-label">Språk</span>
          <span className="profile-value">{details.language || 'Svenska'}</span>
        </div>
      </div>
    </div>
  )
}

// 2. Format Encounter Setting (classCode)
function formatClassCode(code: string) {
  switch (code) {
    case 'AMB': return 'Öppenvård / Mottagning'
    case 'EMER': return 'Akut'
    case 'IMP': return 'Slutenvård'
    default: return code || 'Mottagning'
  }
}

// 3. Format Date or Period Range
function formatPeriod(start: string, end: string) {
  if (!start && !end) return 'Okänt datum'
  if (start && end && start !== end) {
    return `${start} – ${end}`
  }
  return start || end
}

// 4. Clinical Journal View (Shared by Patient and Doctor)
type JournalTab = 'conditions' | 'observations' | 'encounters' | 'images'

function JournalSection({
  journal,
  images,
  patientFhirId,
  canUploadImages,
  onImageUploaded,
  tab,
  onSelectTab,
}: {
  journal: PatientJournal
  images: ImageMetadata[]
  patientFhirId: string
  canUploadImages: boolean
  onImageUploaded: (image: ImageMetadata) => void
  tab: JournalTab
  onSelectTab: (tab: JournalTab) => void
}) {
  return (
    <div>
      {/* Tab Navigation */}
      <div className="journal-tabs-bar">
        <button
          className={`journal-tab-btn ${tab === 'conditions' ? 'active' : ''}`}
          onClick={() => onSelectTab('conditions')}
        >
          🩺 Diagnoser
          <span className="tab-badge">{journal.conditions.length}</span>
        </button>
        <button
          className={`journal-tab-btn ${tab === 'observations' ? 'active' : ''}`}
          onClick={() => onSelectTab('observations')}
        >
          📋 Mätvärden & Anteckningar
          <span className="tab-badge">{journal.observations.length}</span>
        </button>
        <button
          className={`journal-tab-btn ${tab === 'encounters' ? 'active' : ''}`}
          onClick={() => onSelectTab('encounters')}
        >
          🏥 Vårdbesök
          <span className="tab-badge">{journal.encounters.length}</span>
        </button>
        <button
          className={`journal-tab-btn ${tab === 'images' ? 'active' : ''}`}
          onClick={() => onSelectTab('images')}
        >
          🖼️ Bilder
          <span className="tab-badge">{images.length}</span>
        </button>
      </div>

      {/* Tab 1: Diagnoser (Conditions) */}
      {tab === 'conditions' && (
        <div className="journal-list">
          {journal.conditions.length === 0 ? (
            <div className="empty-state">Inga registrerade diagnoser.</div>
          ) : (
            journal.conditions.map((c) => (
              <div key={c.id} className="journal-card">
                <div className="card-top-row">
                  <h4 className="card-title">{c.display}</h4>
                  <div className="card-meta-tags">
                    {c.code && <span className="code-tag">SNOMED: {c.code}</span>}
                    <span
                      className={`status-badge ${
                        c.clinicalStatus === 'active' ? 'status-active' : 'status-resolved'
                      }`}
                    >
                      {c.clinicalStatus}
                    </span>
                  </div>
                </div>
                {c.note && <div className="card-note">"{c.note}"</div>}
                <div className="card-footer">
                  <span><strong>Fastställd:</strong> {c.date || 'Okänt datum'}</span>
                  {c.endDate && <span><strong>Avslutad:</strong> {c.endDate}</span>}
                  {c.authorName && <span><strong>Läkare:</strong> {c.authorName}</span>}
                </div>
              </div>
            ))
          )}
        </div>
      )}

      {/* Tab 2: Mätvärden & Anteckningar (Observations) */}
      {tab === 'observations' && (
        <div className="journal-list">
          {journal.observations.length === 0 ? (
            <div className="empty-state">Inga mätvärden eller anteckningar.</div>
          ) : (
            journal.observations.map((o) => (
              <div key={o.id} className="journal-card">
                <div className="card-top-row">
                  <h4 className="card-title">{o.display}</h4>
                  <div className="card-meta-tags">
                    {o.code && <span className="code-tag">{o.code}</span>}
                    {o.category && (
                      <span className="code-tag" style={{ textTransform: 'capitalize' }}>
                        {o.category}
                      </span>
                    )}
                  </div>
                </div>
                {o.value && <div className="card-value">{o.value}</div>}
                {o.note && <div className="card-note">"{o.note}"</div>}
                <div className="card-footer">
                  <span><strong>Datum:</strong> {o.date || 'Okänt datum'}</span>
                  {o.authorName && <span><strong>Utförd av:</strong> {o.authorName}</span>}
                </div>
              </div>
            ))
          )}
        </div>
      )}

      {/* Tab 3: Vårdbesök (Encounters) */}
      {tab === 'encounters' && (
        <div className="journal-list">
          {journal.encounters.length === 0 ? (
            <div className="empty-state">Inga registrerade vårdbesök.</div>
          ) : (
            journal.encounters.map((e) => (
              <div key={e.id} className="journal-card">
                <div className="card-top-row">
                  <h4 className="card-title">{e.type}</h4>
                  <span className="status-badge status-active">{formatClassCode(e.classCode)}</span>
                </div>
                {e.reason && (
                  <p style={{ fontSize: 13, color: '#475569', margin: '4px 0 8px 0' }}>
                    <strong>Kontaktorsak:</strong> {e.reason}
                  </p>
                )}
                <div className="card-footer">
                  <span><strong>Period:</strong> {formatPeriod(e.periodStart, e.periodEnd)}</span>
                  {e.practitionerName && <span><strong>Läkare:</strong> {e.practitionerName}</span>}
                  {e.organizationName && <span><strong>Vårdgivare:</strong> {e.organizationName}</span>}
                </div>
              </div>
            ))
          )}
        </div>
      )}

      {/* Tab 4: Bilder */}
      {tab === 'images' && (
        <PatientImagesSection
          key={patientFhirId}
          patientFhirId={patientFhirId}
          canUpload={canUploadImages}
          images={images}
          onImageUploaded={onImageUploaded}
        />
      )}
    </div>
  )
}

// 5. Messages Section (Shared by Patient and Doctor)
function MessagesSection({ currentUser }: { currentUser: User }) {
  const isPatient = currentUser.role === 'PATIENT'
  const [tab, setTab] = useState<'inbox' | 'sent' | 'compose'>('inbox')
  const [inbox, setInbox] = useState<MessageResponse[]>([])
  const [sent, setSent] = useState<MessageResponse[]>([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [success, setSuccess] = useState<string | null>(null)

  // Active thread/conversation view
  const [activeConversationId, setActiveConversationId] = useState<string | null>(null)
  const [activeSubject, setActiveSubject] = useState('')
  const [conversationMessages, setConversationMessages] = useState<MessageResponse[]>([])
  const [loadingConversation, setLoadingConversation] = useState(false)

  // Reply state
  const [replyContent, setReplyContent] = useState('')
  const [replying, setReplying] = useState(false)
  const [replyError, setReplyError] = useState<string | null>(null)

  // Compose state (Patient only)
  const [recipients, setRecipients] = useState<Recipient[]>([])
  const [composeRecipientId, setComposeRecipientId] = useState('')
  const [composeSubject, setComposeSubject] = useState('')
  const [composeContent, setComposeContent] = useState('')
  const [sending, setSending] = useState(false)

  const loadMessages = async () => {
    setLoading(true)
    setError(null)
    try {
      const [inboxData, sentData] = await Promise.all([getInbox(), getSent()])
      setInbox(inboxData)
      setSent(sentData)
    } catch (err: any) {
      setError(err.message || 'Kunde inte hämta meddelanden')
    } finally {
      setLoading(false)
    }
  }

  const loadRecipients = async () => {
    if (!isPatient) return
    try {
      const data = await getRecipients()
      setRecipients(data)
      if (data.length > 0 && !composeRecipientId) {
        setComposeRecipientId(data[0].id)
      }
    } catch (err: any) {
      console.error('Kunde inte ladda mottagare:', err)
    }
  }

  useEffect(() => {
    loadMessages()
    if (isPatient) {
      loadRecipients()
    }
  }, [])

  const openConversation = async (conversationId: string, subject: string) => {
    setActiveConversationId(conversationId)
    setActiveSubject(subject)
    setLoadingConversation(true)
    setReplyError(null)
    setReplyContent('')
    try {
      const messages = await getConversation(conversationId)
      setConversationMessages(messages)
    } catch (err: any) {
      setError(err.message || 'Kunde inte hämta konversationen')
      setActiveConversationId(null)
    } finally {
      setLoadingConversation(false)
    }
  }

  const handleReply = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!replyContent.trim()) {
      setReplyError('Svaret får inte vara tomt.')
      return
    }
    if (conversationMessages.length === 0) return

    const latestMessage = conversationMessages[conversationMessages.length - 1]
    setReplying(true)
    setReplyError(null)

    try {
      const reply = await replyMessage(latestMessage.id, { content: replyContent.trim() })
      setConversationMessages((prev) => [...prev, reply])
      setReplyContent('')
      loadMessages()
    } catch (err: any) {
      setReplyError(err.message || 'Kunde inte skicka svar')
    } finally {
      setReplying(false)
    }
  }

  const handleSendMessage = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!composeRecipientId) {
      setError('Välj en mottagare.')
      return
    }
    if (!composeSubject.trim()) {
      setError('Ämne får inte vara tomt.')
      return
    }
    if (!composeContent.trim()) {
      setError('Meddelande får inte vara tomt.')
      return
    }

    setSending(true)
    setError(null)
    setSuccess(null)

    try {
      const newMsg = await sendMessage({
        recipientId: composeRecipientId,
        subject: composeSubject.trim(),
        content: composeContent.trim(),
      })
      setSuccess('Meddelandet har skickats!')
      setComposeSubject('')
      setComposeContent('')
      setTab('sent')
      await loadMessages()
      openConversation(newMsg.conversationId, newMsg.subject)
    } catch (err: any) {
      setError(err.message || 'Kunde inte skicka meddelande')
    } finally {
      setSending(false)
    }
  }

  const formatTimestamp = (isoString: string) => {
    if (!isoString) return ''
    try {
      const d = new Date(isoString)
      return d.toLocaleDateString('sv-SE', {
        year: 'numeric',
        month: 'short',
        day: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      })
    } catch {
      return isoString
    }
  }

  // View: Conversation Thread
  if (activeConversationId) {
    return (
      <div className="profile-card" style={{ marginTop: 16 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16, borderBottom: '1px solid #e2e8f0', paddingBottom: 12 }}>
          <div>
            <button
              onClick={() => { setActiveConversationId(null); setConversationMessages([]); }}
              className="btn-back"
              style={{ marginRight: 12 }}
            >
              &larr; Tillbaka till listan
            </button>
            <strong style={{ fontSize: 16, color: '#0f172a' }}>{activeSubject}</strong>
          </div>
        </div>

        {loadingConversation ? (
          <p style={{ textAlign: 'center', padding: 30, color: '#64748b' }}>Hämtar konversation...</p>
        ) : (
          <div>
            {/* Chronological Chat Stream */}
            <div style={{ display: 'flex', flexDirection: 'column', gap: 12, marginBottom: 20 }}>
              {conversationMessages.map((m) => {
                const isMe = m.senderId === currentUser.id
                return (
                  <div
                    key={m.id}
                    style={{
                      alignSelf: isMe ? 'flex-end' : 'flex-start',
                      maxWidth: '75%',
                      backgroundColor: isMe ? '#eff6ff' : '#ffffff',
                      border: isMe ? '1px solid #bfdbfe' : '1px solid #e2e8f0',
                      borderRadius: 10,
                      padding: '12px 16px',
                      boxShadow: '0 1px 2px 0 rgba(0, 0, 0, 0.05)',
                    }}
                  >
                    <div style={{ display: 'flex', justifyContent: 'space-between', gap: 16, marginBottom: 6, fontSize: 12 }}>
                      <strong>{isMe ? 'Du (' + m.senderName + ')' : m.senderName}</strong>
                      <span style={{ color: '#64748b' }}>{formatTimestamp(m.sentAt)}</span>
                    </div>
                    <div style={{ fontSize: 14, color: '#1e293b', whiteSpace: 'pre-wrap' }}>{m.content}</div>
                  </div>
                )
              })}
            </div>

            {/* Quick Reply Form */}
            <form onSubmit={handleReply} style={{ borderTop: '1px solid #e2e8f0', paddingTop: 16 }}>
              {replyError && (
                <div className="error-banner" style={{ marginBottom: 12 }}>
                  ⚠️ {replyError}
                </div>
              )}
              <div className="form-group">
                <label htmlFor="reply-content" style={{ fontWeight: 600 }}>Skriv svar</label>
                <textarea
                  id="reply-content"
                  className="form-control"
                  rows={3}
                  placeholder="Skriv ditt svar i ärendet..."
                  value={replyContent}
                  onChange={(e) => setReplyContent(e.target.value)}
                />
              </div>
              <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                <button type="submit" className="btn-action" disabled={replying || !replyContent.trim()}>
                  {replying ? 'Skickar...' : 'Skicka svar'}
                </button>
              </div>
            </form>
          </div>
        )}
      </div>
    )
  }

  // View: Message Center (Inbox / Sent / Compose)
  return (
    <div>
      {error && <div className="error-banner">{error}</div>}
      {success && (
        <div style={{ backgroundColor: '#f0fdf4', border: '1px solid #bbf7d0', color: '#166534', padding: '10px 14px', borderRadius: 6, fontSize: 13, marginBottom: 16 }}>
          ✓ {success}
        </div>
      )}

      {/* Message Navigation Tabs */}
      <div className="journal-tabs-bar">
        <button
          className={`journal-tab-btn ${tab === 'inbox' ? 'active' : ''}`}
          onClick={() => { setTab('inbox'); setError(null); setSuccess(null); }}
        >
          📥 Mottagna meddelanden
          <span className="tab-badge">{inbox.length}</span>
        </button>
        <button
          className={`journal-tab-btn ${tab === 'sent' ? 'active' : ''}`}
          onClick={() => { setTab('sent'); setError(null); setSuccess(null); }}
        >
          📤 Skickade meddelanden
          <span className="tab-badge">{sent.length}</span>
        </button>
        {isPatient && (
          <button
            className={`journal-tab-btn ${tab === 'compose' ? 'active' : ''}`}
            onClick={() => { setTab('compose'); setError(null); setSuccess(null); loadRecipients(); }}
          >
            ✏️ Nytt ärende
          </button>
        )}
      </div>

      {loading ? (
        <p style={{ textAlign: 'center', padding: 40, color: '#64748b' }}>Hämtar meddelanden...</p>
      ) : (
        <>
          {/* Tab: Compose (Patient) */}
          {tab === 'compose' && isPatient && (
            <div className="profile-card" style={{ marginTop: 16 }}>
              <h3>✏️ Skriv nytt meddelande till vården</h3>
              <p style={{ fontSize: 13, color: '#64748b', marginBottom: 16 }}>
                Ditt meddelande besvaras av behandlande läkare eller vårdpersonal.
              </p>
              <form onSubmit={handleSendMessage}>
                <div className="form-group">
                  <label htmlFor="compose-recipient">Mottagare (Läkare / Personal)</label>
                  <select
                    id="compose-recipient"
                    className="form-control"
                    value={composeRecipientId}
                    onChange={(e) => setComposeRecipientId(e.target.value)}
                    required
                  >
                    {recipients.length === 0 ? (
                      <option value="">Ingen vårdpersonal tillgänglig</option>
                    ) : (
                      recipients.map((r) => (
                        <option key={r.id} value={r.id}>
                          {r.firstName} {r.lastName} ({r.role === 'DOCTOR' ? 'Läkare' : 'Personal'})
                        </option>
                      ))
                    )}
                  </select>
                </div>

                <div className="form-group">
                  <label htmlFor="compose-subject">Ämne</label>
                  <input
                    id="compose-subject"
                    className="form-control"
                    placeholder="t.ex. Fråga om receptförnyelse, provsvar..."
                    value={composeSubject}
                    onChange={(e) => setComposeSubject(e.target.value)}
                    maxLength={150}
                    required
                  />
                </div>

                <div className="form-group">
                  <label htmlFor="compose-content">Meddelande</label>
                  <textarea
                    id="compose-content"
                    className="form-control"
                    rows={4}
                    placeholder="Beskriv ditt ärende eller ställ din fråga..."
                    value={composeContent}
                    onChange={(e) => setComposeContent(e.target.value)}
                    required
                  />
                </div>

                <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 8 }}>
                  <button
                    type="button"
                    className="btn-back"
                    onClick={() => setTab('inbox')}
                    disabled={sending}
                  >
                    Avbryt
                  </button>
                  <button type="submit" className="btn-action" disabled={sending || !composeSubject.trim() || !composeContent.trim()}>
                    {sending ? 'Skickar...' : 'Skicka meddelande'}
                  </button>
                </div>
              </form>
            </div>
          )}

          {/* Tab: Inbox */}
          {tab === 'inbox' && (
            <div className="journal-list">
              {inbox.length === 0 ? (
                <div className="empty-state">Inga mottagna meddelanden.</div>
              ) : (
                inbox.map((msg) => (
                  <div
                    key={msg.id}
                    className="journal-card"
                    style={{ cursor: 'pointer', transition: 'border-color 0.15s ease' }}
                    onClick={() => openConversation(msg.conversationId, msg.subject)}
                  >
                    <div className="card-top-row">
                      <h4 className="card-title">{msg.subject}</h4>
                      <span className="code-tag">{formatTimestamp(msg.sentAt)}</span>
                    </div>
                    <p style={{ fontSize: 13, color: '#334155', margin: '6px 0 10px 0' }}>
                      {msg.content.length > 100 ? msg.content.substring(0, 100) + '...' : msg.content}
                    </p>
                    <div className="card-footer" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                      <span><strong>Från:</strong> {msg.senderName}</span>
                      <span style={{ color: '#2563eb', fontWeight: 600, fontSize: 12 }}>Öppna ärende &rarr;</span>
                    </div>
                  </div>
                ))
              )}
            </div>
          )}

          {/* Tab: Sent */}
          {tab === 'sent' && (
            <div className="journal-list">
              {sent.length === 0 ? (
                <div className="empty-state">Inga skickade meddelanden.</div>
              ) : (
                sent.map((msg) => (
                  <div
                    key={msg.id}
                    className="journal-card"
                    style={{ cursor: 'pointer', transition: 'border-color 0.15s ease' }}
                    onClick={() => openConversation(msg.conversationId, msg.subject)}
                  >
                    <div className="card-top-row">
                      <h4 className="card-title">{msg.subject}</h4>
                      <span className="code-tag">{formatTimestamp(msg.sentAt)}</span>
                    </div>
                    <p style={{ fontSize: 13, color: '#334155', margin: '6px 0 10px 0' }}>
                      {msg.content.length > 100 ? msg.content.substring(0, 100) + '...' : msg.content}
                    </p>
                    <div className="card-footer" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                      <span><strong>Till:</strong> {msg.recipientName}</span>
                      <span style={{ color: '#2563eb', fontWeight: 600, fontSize: 12 }}>Öppna ärende &rarr;</span>
                    </div>
                  </div>
                ))
              )}
            </div>
          )}
        </>
      )}
    </div>
  )
}

// =========================================================
// MAIN APP COMPONENT
// =========================================================

export default function App() {
  const [user, setUser] = useState<User | null>(() => getStoredUser())
  const [isLogin, setIsLogin] = useState<boolean>(() => window.location.pathname !== '/signup')
  const [error, setError] = useState<string | null>(null)
  const [successMessage, setSuccessMessage] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)

  // Auth / Signup state
  const [identifier, setIdentifier] = useState('')
  const [identity, setIdentity] = useState<ClinicalIdentity | null>(null)
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')

  // Patient Dashboard / Journal state
  const [view, setView] = useState<'dashboard' | 'journal' | 'messages'>('dashboard')
  const [patientDetails, setPatientDetails] = useState<PatientDetails | null>(null)
  const [journal, setJournal] = useState<PatientJournal | null>(null)
  const [patientImages, setPatientImages] = useState<ImageMetadata[]>([])
  const [loadingJournal, setLoadingJournal] = useState(false)
  const [journalTab, setJournalTab] = useState<JournalTab>('conditions')

  // Doctor Patient Lookup state (for Doctors and Staff)
  const [doctorView, setDoctorView] = useState<'patients' | 'search' | 'messages'>('patients')
  const [doctorPatientId, setDoctorPatientId] = useState('')
  const [doctorSelectedPatient, setDoctorSelectedPatient] = useState<PatientDetails | null>(null)
  const [doctorJournal, setDoctorJournal] = useState<PatientJournal | null>(null)
  const [doctorImages, setDoctorImages] = useState<ImageMetadata[]>([])
  const [loadingDoctorJournal, setLoadingDoctorJournal] = useState(false)

  // Clinical Actions state (Doctor / Staff)
  const [activeAction, setActiveAction] = useState<'note' | 'condition' | null>(null)
  const [noteText, setNoteText] = useState('')
  const [conditionDiagnosis, setConditionDiagnosis] = useState('')
  const [conditionNote, setConditionNote] = useState('')
  const [actionSubmitting, setActionSubmitting] = useState(false)
  const [actionError, setActionError] = useState<string | null>(null)
  const [actionSuccess, setActionSuccess] = useState<string | null>(null)

  // 1. Fetch Patient Demographics on mount for logged-in Patient
  useEffect(() => {
    if (user && user.role === 'PATIENT' && user.fhirId) {
      getPatientDetails(user.fhirId)
        .then((details) => setPatientDetails(details))
        .catch((err) => console.error('Failed to load profile details:', err))
    }
  }, [user])

  // Sync state with browser navigation
  useEffect(() => {
    const handlePopState = () => {
      setIsLogin(window.location.pathname !== '/signup')
      setError(null)
      setSuccessMessage(null)
    }
    window.addEventListener('popstate', handlePopState)
    return () => window.removeEventListener('popstate', handlePopState)
  }, [])

  const switchTab = (toLogin: boolean) => {
    setIsLogin(toLogin)
    setError(null)
    setSuccessMessage(null)
    setIdentity(null)
    setIdentifier('')
    setEmail('')
    setPassword('')
    window.history.pushState(null, '', toLogin ? '/login' : '/signup')
  }

  // --- Auth Handlers ---
  const handleVerify = async (e: React.FormEvent) => {
    e.preventDefault()
    setError(null)
    setSuccessMessage(null)
    if (!identifier.trim()) {
      setError('Ange personnummer eller personal-ID.')
      return
    }

    setLoading(true)
    try {
      const result = await lookupIdentity(identifier.trim())
      setIdentity(result)
    } catch (err: any) {
      setError(err.message || 'Kunde inte hitta identitet i HAPI')
    } finally {
      setLoading(false)
    }
  }

  const handleSubmitCredentials = async (e: React.FormEvent) => {
    e.preventDefault()
    setError(null)
    setSuccessMessage(null)

    setLoading(true)
    try {
      if (isLogin) {
        const loggedInUser = await login({ email: email.trim(), password })
        setStoredUser(loggedInUser)
        setUser(loggedInUser)
        setPassword('')
        window.history.pushState(null, '', '/')
      } else {
        if (!identity) return
        await signup({
          fhirId: identity.fhirId,
          firstName: identity.firstName,
          lastName: identity.lastName,
          role: identity.role,
          email: email.trim(),
          password,
        })
        setIsLogin(true)
        setPassword('')
        setIdentity(null)
        setIdentifier('')
        setSuccessMessage('Konto skapat! Vänligen logga in med dina uppgifter.')
        window.history.pushState(null, '', '/login')
      }
    } catch (err: any) {
      setError(err.message || 'Inloggning/registrering misslyckades')
    } finally {
      setLoading(false)
    }
  }

  const handleLogout = () => {
    clearImageBlobCache()
    setStoredUser(null)
    setUser(null)
    setPatientDetails(null)
    setJournal(null)
    setPatientImages([])
    setDoctorSelectedPatient(null)
    setDoctorJournal(null)
    setDoctorImages([])
    setView('dashboard')
    switchTab(true)
  }

  // 2. Lazy Load Patient Journal on demand
  const handleOpenJournal = async (targetFhirId: string) => {
    setView('journal')
    if (journal && patientDetails?.id === targetFhirId) {
      return // Already loaded
    }

    setLoadingJournal(true)
    try {
      const [journalData, imagesData] = await Promise.all([
        getPatientJournal(targetFhirId),
        listPatientImages(targetFhirId),
      ])
      setJournal(journalData)
      setPatientImages(imagesData)
    } catch (err: any) {
      setError(err.message || 'Kunde inte hämta journaldata')
    } finally {
      setLoadingJournal(false)
    }
  }

  // 3. Doctor opens a patient's demographics, journal & images by ID or personnummer
  const openDoctorPatient = async (rawIdentifier: string) => {
    if (!rawIdentifier.trim()) return

    setDoctorView('patients')
    setDoctorPatientId(rawIdentifier.trim())
    setLoadingDoctorJournal(true)
    setError(null)
    try {
      let resolvedFhirId = rawIdentifier.trim()
      // If it looks like a personnummer or custom ID, lookup fhirId first
      if (!resolvedFhirId.includes('-') || resolvedFhirId.length < 20) {
        const idResult = await lookupIdentity(resolvedFhirId)
        resolvedFhirId = idResult.fhirId
      }

      // Fetch demographics, clinical journal, and images in parallel!
      const [details, journalData, imagesData] = await Promise.all([
        getPatientDetails(resolvedFhirId),
        getPatientJournal(resolvedFhirId),
        listPatientImages(resolvedFhirId),
      ])

      setDoctorSelectedPatient(details)
      setDoctorJournal(journalData)
      setDoctorImages(imagesData)
      setActiveAction(null)
      setActionError(null)
      setActionSuccess(null)
    } catch (err: any) {
      setError(err.message || 'Kunde inte hitta eller öppna patientens journal')
    } finally {
      setLoadingDoctorJournal(false)
    }
  }

  const handleDoctorLookup = async (e: React.FormEvent) => {
    e.preventDefault()
    await openDoctorPatient(doctorPatientId)
  }

  // 4. Clinical writes (Doctor / Staff)
  const handleCreateNote = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!doctorSelectedPatient) return

    // 1. Instant client-side check
    if (!noteText.trim()) {
      setActionError('Anteckningstext får inte vara tom.')
      return
    }

    setActionSubmitting(true)
    setActionError(null)
    setActionSuccess(null)

    try {
      const created = await createNote(doctorSelectedPatient.id, { text: noteText })
      setDoctorJournal((prev) =>
        prev ? { ...prev, observations: [created, ...prev.observations] } : null
      )
      setNoteText('')
      setActiveAction(null)
      setActionSuccess('Patientnotering sparad!')
      setJournalTab('observations')
    } catch (err: any) {
      setActionError(err.message || 'Ett oväntat fel uppstod vid sparande')
    } finally {
      setActionSubmitting(false)
    }
  }

  const handleCreateCondition = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!doctorSelectedPatient) return

    // 1. Instant client-side check
    if (!conditionDiagnosis.trim()) {
      setActionError('Diagnosnamn får inte vara tomt.')
      return
    }

    setActionSubmitting(true)
    setActionError(null)
    setActionSuccess(null)

    try {
      const created = await createCondition(doctorSelectedPatient.id, {
        diagnosis: conditionDiagnosis,
        note: conditionNote || undefined,
      })
      setDoctorJournal((prev) =>
        prev ? { ...prev, conditions: [created, ...prev.conditions] } : null
      )
      setConditionDiagnosis('')
      setConditionNote('')
      setActiveAction(null)
      setActionSuccess('Diagnos fastställd!')
      setJournalTab('conditions')
    } catch (err: any) {
      setActionError(err.message || 'Ett oväntat fel uppstod vid fastställande')
    } finally {
      setActionSubmitting(false)
    }
  }

  // =========================================================
  // VIEW: AUTHENTICATED PORTAL
  // =========================================================
  if (user) {
    const isPatient = user.role === 'PATIENT'

    return (
      <div className="portal-container">
        {/* Navigation Bar */}
        <header className="portal-navbar">
          <div className="navbar-brand">
            <h2>🏥 Journalsystem</h2>
          </div>
          <div className="navbar-user">
            <span>
              <strong>{user.firstName} {user.lastName}</strong>
            </span>
            <span className="role-badge">{user.role.toLowerCase()}</span>
            <button onClick={handleLogout} className="btn-logout">
              Logga ut
            </button>
          </div>
        </header>

        {error && <div className="error-banner">{error}</div>}

        {/* ---------------- PATIENT VIEW ---------------- */}
        {isPatient && (
          <>
            {view === 'dashboard' ? (
              // Dashboard Overview (Lazy loads nothing heavy)
              <>
                {patientDetails ? (
                  <PatientProfileCard details={patientDetails} />
                ) : (
                  <p style={{ textAlign: 'center', color: '#64748b' }}>Hämtar profil...</p>
                )}

                {/* Navigation Action Cards */}
                <div className="action-grid">
                  <div className="action-card">
                    <div>
                      <div className="action-icon">🩺</div>
                      <h4>Min Journal</h4>
                      <p>Läs dina fastställda diagnoser, labbsvar, vitala mätvärden och tidigare vårdbesök.</p>
                    </div>
                    <button
                      onClick={() => user.fhirId && handleOpenJournal(user.fhirId)}
                      className="btn-action"
                    >
                      Öppna Journal &rarr;
                    </button>
                  </div>

                  <div className="action-card">
                    <div>
                      <div className="action-icon">💬</div>
                      <h4>Meddelanden</h4>
                      <p>Kommunicera säkert och ställ frågor till din läkare eller vårdpersonal.</p>
                    </div>
                    <button
                      onClick={() => setView('messages')}
                      className="btn-action"
                    >
                      Öppna Meddelanden &rarr;
                    </button>
                  </div>
                </div>
              </>
            ) : view === 'journal' ? (
              // Dedicated Journal View
              <div>
                <div className="journal-header-bar">
                  <button onClick={() => setView('dashboard')} className="btn-back">
                    &larr; Tillbaka till översikt
                  </button>
                  <h2>Min Medicinska Journal</h2>
                </div>

                {loadingJournal ? (
                  <p style={{ textAlign: 'center', padding: 40, color: '#64748b' }}>
                    Hämtar journalposter från HAPI FHIR...
                  </p>
                ) : journal && user.fhirId ? (
                  <JournalSection
                    journal={journal}
                    images={patientImages}
                    patientFhirId={user.fhirId}
                    canUploadImages={false}
                    onImageUploaded={(img) => setPatientImages((prev) => [img, ...prev])}
                    tab={journalTab}
                    onSelectTab={setJournalTab}
                  />
                ) : null}
              </div>
            ) : (
              // Dedicated Messages View
              <div>
                <div className="journal-header-bar">
                  <button onClick={() => setView('dashboard')} className="btn-back">
                    &larr; Tillbaka till översikt
                  </button>
                  <h2>Mina Meddelanden & Ärenden</h2>
                </div>
                <MessagesSection currentUser={user} />
              </div>
            )}
          </>
        )}

        {/* ---------------- DOCTOR / STAFF VIEW ---------------- */}
        {!isPatient && (
          <div>
            {/* Top Navigation Tabs for Doctor */}
            <div className="journal-tabs-bar" style={{ marginBottom: 20 }}>
              <button
                className={`journal-tab-btn ${doctorView === 'patients' ? 'active' : ''}`}
                onClick={() => setDoctorView('patients')}
              >
                👥 Patientöversikt &amp; Journal
              </button>
              <button
                className={`journal-tab-btn ${doctorView === 'search' ? 'active' : ''}`}
                onClick={() => setDoctorView('search')}
              >
                🔍 Sök
              </button>
              <button
                className={`journal-tab-btn ${doctorView === 'messages' ? 'active' : ''}`}
                onClick={() => setDoctorView('messages')}
              >
                💬 Meddelanden
              </button>
            </div>

            {doctorView === 'messages' ? (
              <MessagesSection currentUser={user} />
            ) : doctorView === 'search' ? (
              <SearchSection currentUser={user} onOpenPatient={openDoctorPatient} />
            ) : (
              <div>
                <div className="profile-card">
                  <h3>👨‍⚕️ Klinisk Patientöversikt</h3>
                  <p style={{ fontSize: 13, color: '#64748b', marginBottom: 16 }}>
                    Som läkare/personal har du behörighet att granska journaldata och personuppgifter för alla patienter i systemet.
                  </p>
                  <form onSubmit={handleDoctorLookup} style={{ display: 'flex', gap: 12 }}>
                    <input
                      className="form-control"
                      style={{ flex: 1 }}
                      placeholder="Ange Patient Personnummer eller FHIR-ID (t.ex. 19710930-7905)"
                      value={doctorPatientId}
                      onChange={(e) => setDoctorPatientId(e.target.value)}
                    />
                    <button type="submit" className="btn-action" style={{ whiteSpace: 'nowrap' }} disabled={loadingDoctorJournal}>
                      {loadingDoctorJournal ? 'Hämtar data...' : 'Öppna Patientjournal'}
                    </button>
                  </form>
                </div>

                {/* Display Complete Patient Profile AND Journal to Doctor */}
                {doctorSelectedPatient && (
                  <div style={{ marginTop: 24 }}>
                    {/* 1. Full Demographic Profile Card for the Doctor! */}
                    <PatientProfileCard details={doctorSelectedPatient} />

                    {/* 2. Clinical Actions Panel (Doctor / Staff) */}
                    <div className="profile-card" style={{ marginTop: 20 }}>
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 12 }}>
                        <div>
                          <h3 style={{ margin: 0, fontSize: 16 }}>🩺 Kliniska åtgärder</h3>
                          <p style={{ margin: '4px 0 0 0', fontSize: 13, color: '#64748b' }}>
                            Skapa nya patientnoteringar eller fastställ diagnoser kopplade till patienten.
                          </p>
                        </div>
                        <div style={{ display: 'flex', gap: 8 }}>
                          <button
                            type="button"
                            className="btn-back"
                            style={activeAction === 'note' ? { backgroundColor: '#e2e8f0', borderColor: '#94a3b8', fontWeight: 600 } : {}}
                            onClick={() => {
                              setActiveAction(activeAction === 'note' ? null : 'note')
                              setActionError(null)
                              setActionSuccess(null)
                            }}
                          >
                            ✍️ Ny patientnotering
                          </button>
                          <button
                            type="button"
                            className="btn-back"
                            style={activeAction === 'condition' ? { backgroundColor: '#e2e8f0', borderColor: '#94a3b8', fontWeight: 600 } : {}}
                            onClick={() => {
                              setActiveAction(activeAction === 'condition' ? null : 'condition')
                              setActionError(null)
                              setActionSuccess(null)
                            }}
                          >
                            ➕ Fastställ diagnos
                          </button>
                        </div>
                      </div>

                      {/* Success Banner */}
                      {actionSuccess && (
                        <div style={{
                          backgroundColor: '#f0fdf4',
                          border: '1px solid #bbf7d0',
                          color: '#166534',
                          padding: '10px 14px',
                          borderRadius: 6,
                          fontSize: 13,
                          marginTop: 16
                        }}>
                          ✓ {actionSuccess}
                        </div>
                      )}

                      {/* Error Banner rendering backend GlobalExceptionHandler message */}
                      {actionError && (
                        <div className="error-banner" style={{ marginTop: 16, marginBottom: 0 }}>
                          ⚠️ {actionError}
                        </div>
                      )}

                      {/* Form: Ny Anteckning (Observation) */}
                      {activeAction === 'note' && (
                        <form onSubmit={handleCreateNote} noValidate style={{ marginTop: 16, paddingTop: 16, borderTop: '1px solid #e2e8f0' }}>
                          <div className="form-group">
                            <label htmlFor="note-text">Anteckningstext</label>
                            <textarea
                              id="note-text"
                              className="form-control"
                              rows={3}
                              placeholder="Skriv patientanteckning (t.ex. Patienten uppvisar god återhämtning efter medicinering...)"
                              value={noteText}
                              onChange={(e) => setNoteText(e.target.value)}
                            />
                          </div>
                          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 8 }}>
                            <button
                              type="button"
                              className="btn-back"
                              onClick={() => { setActiveAction(null); setActionError(null); }}
                              disabled={actionSubmitting}
                            >
                              Avbryt
                            </button>
                            <button type="submit" className="btn-action" disabled={actionSubmitting}>
                              {actionSubmitting ? 'Sparar...' : 'Spara anteckning'}
                            </button>
                          </div>
                        </form>
                      )}

                      {/* Form: Fastställ Diagnos (Condition) */}
                      {activeAction === 'condition' && (
                        <form onSubmit={handleCreateCondition} noValidate style={{ marginTop: 16, paddingTop: 16, borderTop: '1px solid #e2e8f0' }}>
                          <div className="form-group">
                            <label htmlFor="condition-diagnosis">Diagnosnamn</label>
                            <input
                              id="condition-diagnosis"
                              className="form-control"
                              placeholder="t.ex. Hypertoni, Typ 2-diabetes, Sinuit..."
                              value={conditionDiagnosis}
                              onChange={(e) => setConditionDiagnosis(e.target.value)}
                            />
                          </div>
                          <div className="form-group">
                            <label htmlFor="condition-note">Kommentar / Notering (valfritt)</label>
                            <textarea
                              id="condition-note"
                              className="form-control"
                              rows={2}
                              placeholder="Valfri klinisk kommentar..."
                              value={conditionNote}
                              onChange={(e) => setConditionNote(e.target.value)}
                            />
                          </div>
                          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 8 }}>
                            <button
                              type="button"
                              className="btn-back"
                              onClick={() => { setActiveAction(null); setActionError(null); }}
                              disabled={actionSubmitting}
                            >
                              Avbryt
                            </button>
                            <button type="submit" className="btn-action" disabled={actionSubmitting}>
                              {actionSubmitting ? 'Fastställer...' : 'Fastställ diagnos'}
                            </button>
                          </div>
                        </form>
                      )}
                    </div>

                    {/* 3. Full Clinical Journal for the Doctor! */}
                    {doctorJournal && (
                      <JournalSection
                        journal={doctorJournal}
                        images={doctorImages}
                        patientFhirId={doctorSelectedPatient.id}
                        canUploadImages={true}
                        onImageUploaded={(img) => setDoctorImages((prev) => [img, ...prev])}
                        tab={journalTab}
                        onSelectTab={setJournalTab}
                      />
                    )}
                  </div>
                )}
              </div>
            )}
          </div>
        )}
      </div>
    )
  }

  // =========================================================
  // VIEW: UNAUTHENTICATED (LOGIN / SIGNUP)
  // =========================================================
  return (
    <div className="auth-card">
      <div className="auth-header">
        <h1>Journalsystem</h1>
        <p>{isLogin ? 'Logga in för att komma åt din vårdjournal' : 'Registrera ditt konto för att komma igång'}</p>
      </div>

      <div className="auth-tabs">
        <button
          type="button"
          className={`auth-tab ${isLogin ? 'active' : ''}`}
          onClick={() => switchTab(true)}
        >
          Logga in
        </button>
        <button
          type="button"
          className={`auth-tab ${!isLogin ? 'active' : ''}`}
          onClick={() => switchTab(false)}
        >
          Skapa konto
        </button>
      </div>

      {error && <div className="error-banner">{error}</div>}
      {successMessage && <div className="success-banner">{successMessage}</div>}

      {isLogin ? (
        <form onSubmit={handleSubmitCredentials}>
          <div className="form-group">
            <label htmlFor="email">E-postadress</label>
            <input
              id="email"
              type="email"
              className="form-control"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="namn@exempel.se"
            />
          </div>

          <div className="form-group">
            <label htmlFor="password">Lösenord</label>
            <input
              id="password"
              type="password"
              className="form-control"
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="••••••••"
            />
          </div>

          <button type="submit" className="btn-primary" disabled={loading}>
            {loading ? 'Loggar in...' : 'Logga in'}
          </button>
        </form>
      ) : (
        <>
          {!identity ? (
            <form onSubmit={handleVerify}>
              <div className="form-group">
                <label htmlFor="identifier">Personnummer eller HSA/Personal-ID</label>
                <input
                  id="identifier"
                  className="form-control"
                  required
                  value={identifier}
                  onChange={(e) => setIdentifier(e.target.value)}
                  placeholder="t.ex. 19710930-7905 eller 9999997395"
                />
                <p className="field-hint">
                  Ange svenskt personnummer (ÅÅÅÅMMDD-XXXX) eller läkar-ID (NPI).
                </p>
              </div>

              <button type="submit" className="btn-primary" disabled={loading}>
                {loading ? 'Söker i HAPI...' : 'Verifiera identitet'}
              </button>
            </form>
          ) : (
            <form onSubmit={handleSubmitCredentials}>
              <div className="verified-box">
                <div className="verified-header">
                  <span className="verified-check">✓</span>
                  Bekräftad Identitet
                </div>
                <div className="verified-details">
                  <div><strong>Namn:</strong> {identity.firstName} {identity.lastName}</div>
                  <div><strong>Roll:</strong> <span className="role-tag">{identity.role}</span></div>
                </div>
              </div>

              <div className="form-group">
                <label htmlFor="signup-email">Välj e-postadress</label>
                <input
                  id="signup-email"
                  type="email"
                  className="form-control"
                  required
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="namn@exempel.se"
                />
              </div>

              <div className="form-group">
                <label htmlFor="signup-password">Välj lösenord</label>
                <input
                  id="signup-password"
                  type="password"
                  className="form-control"
                  required
                  minLength={6}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Minst 6 tecken"
                />
              </div>

              <button type="submit" className="btn-primary" disabled={loading}>
                {loading ? 'Skapar konto...' : 'Slutför registrering'}
              </button>
            </form>
          )}
        </>
      )}
    </div>
  )
}
