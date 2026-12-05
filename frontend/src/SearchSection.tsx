import React, { useState } from 'react';
import {
  getPractitionerEncounters,
  getPractitionerPatients,
  searchPatients,
  searchPractitioners,
  type PatientSummary,
  type PractitionerSummary,
  type SearchEncounterSummary,
  type User,
} from './api';

export function SearchSection({
  currentUser,
  onOpenPatient,
}: {
  currentUser: User;
  onOpenPatient: (patientFhirId: string) => void;
}) {
  const [mode, setMode] = useState<'patients' | 'practitioners'>('patients');

  // Patient search state
  const [patientName, setPatientName] = useState('');
  const [conditionQuery, setConditionQuery] = useState('');
  const [patientResults, setPatientResults] = useState<PatientSummary[] | null>(null);
  const [searchingPatients, setSearchingPatients] = useState(false);
  const [patientError, setPatientError] = useState<string | null>(null);

  // Practitioner search state
  const [practitionerName, setPractitionerName] = useState('');
  const [practitioners, setPractitioners] = useState<PractitionerSummary[] | null>(null);
  const [searchingPractitioners, setSearchingPractitioners] = useState(false);
  const [selectedPractitioner, setSelectedPractitioner] = useState<PractitionerSummary | null>(null);

  // Selected practitioner's patients or encounters
  const [practitionerSubTab, setPractitionerSubTab] = useState<'patients' | 'encounters'>('patients');
  const [encounterDate, setEncounterDate] = useState('');
  const [doctorPatients, setDoctorPatients] = useState<PatientSummary[] | null>(null);
  const [doctorEncounters, setDoctorEncounters] = useState<SearchEncounterSummary[] | null>(null);
  const [loadingDoctorData, setLoadingDoctorData] = useState(false);
  const [practitionerError, setPractitionerError] = useState<string | null>(null);

  const handlePatientSearch = async (e: React.FormEvent) => {
    e.preventDefault();
    setPatientError(null);
    setSearchingPatients(true);
    try {
      const results = await searchPatients(patientName, conditionQuery);
      setPatientResults(results);
    } catch (err: unknown) {
      setPatientError(err instanceof Error ? err.message : 'Sökning misslyckades');
    } finally {
      setSearchingPatients(false);
    }
  };

  const handlePractitionerSearch = async (e: React.FormEvent) => {
    e.preventDefault();
    setPractitionerError(null);
    setSearchingPractitioners(true);
    try {
      const results = await searchPractitioners(practitionerName);
      setPractitioners(results);
    } catch (err: unknown) {
      setPractitionerError(err instanceof Error ? err.message : 'Sökning misslyckades');
    } finally {
      setSearchingPractitioners(false);
    }
  };

  const loadPractitionerPatients = async (practitioner: PractitionerSummary) => {
    setSelectedPractitioner(practitioner);
    setPractitionerSubTab('patients');
    setPractitionerError(null);
    setLoadingDoctorData(true);
    try {
      const results = await getPractitionerPatients(practitioner.id);
      setDoctorPatients(results);
    } catch (err: unknown) {
      setPractitionerError(err instanceof Error ? err.message : 'Kunde inte hämta patienter');
    } finally {
      setLoadingDoctorData(false);
    }
  };

  const loadPractitionerEncounters = async (
    practitioner: PractitionerSummary,
    date?: string,
  ) => {
    setSelectedPractitioner(practitioner);
    setPractitionerSubTab('encounters');
    setPractitionerError(null);
    setLoadingDoctorData(true);
    try {
      const results = await getPractitionerEncounters(practitioner.id, date);
      setDoctorEncounters(results);
    } catch (err: unknown) {
      setPractitionerError(err instanceof Error ? err.message : 'Kunde inte hämta vårdbesök');
    } finally {
      setLoadingDoctorData(false);
    }
  };

  const handleSelectSelf = () => {
    if (!currentUser.fhirId) return;
    const selfPractitioner: PractitionerSummary = {
      id: currentUser.fhirId,
      firstName: currentUser.firstName,
      lastName: currentUser.lastName,
      gender: '',
    };
    loadPractitionerPatients(selfPractitioner);
  };

  return (
    <div>
      {/* Sub-navigation */}
      <div className="journal-tabs-bar" style={{ marginBottom: 16 }}>
        <button
          type="button"
          className={`journal-tab-btn ${mode === 'patients' ? 'active' : ''}`}
          onClick={() => setMode('patients')}
        >
          👤 Sök patienter (namn / diagnos)
        </button>
        <button
          type="button"
          className={`journal-tab-btn ${mode === 'practitioners' ? 'active' : ''}`}
          onClick={() => setMode('practitioners')}
        >
          👨‍⚕️ Läkare, patienter &amp; vårdbesök
        </button>
      </div>

      {/* MODE 1: Search Patients by Name / Condition */}
      {mode === 'patients' && (
        <div>
          <div className="profile-card">
            <h3>🔍 Sök patienter</h3>
            <p style={{ fontSize: 13, color: '#64748b', marginBottom: 14 }}>
              Ange namn, diagnos/tillstånd (prefix, t.ex. <em>Hypertension</em> eller <em>Akut</em>), eller båda samtidigt.
            </p>
            <form onSubmit={handlePatientSearch} style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
              <input
                className="form-control"
                style={{ flex: 1, minWidth: 200 }}
                placeholder="Patientnamn (t.ex. Gustafsson)"
                value={patientName}
                onChange={(e) => setPatientName(e.target.value)}
              />
              <input
                className="form-control"
                style={{ flex: 1, minWidth: 200 }}
                placeholder="Diagnos / tillstånd (t.ex. Hypertension)"
                value={conditionQuery}
                onChange={(e) => setConditionQuery(e.target.value)}
              />
              <button
                type="submit"
                className="btn-action"
                disabled={searchingPatients}
                style={{ whiteSpace: 'nowrap' }}
              >
                {searchingPatients ? 'Söker...' : 'Sök patienter'}
              </button>
            </form>
            {patientError && (
              <div className="error-banner" style={{ marginTop: 12, marginBottom: 0 }}>
                ⚠️ {patientError}
              </div>
            )}
          </div>

          {patientResults && (
            <div style={{ marginTop: 16 }}>
              <p style={{ fontSize: 13, color: '#64748b', marginBottom: 10 }}>
                Hittade <strong>{patientResults.length}</strong> patient(er)
              </p>
              {patientResults.length === 0 ? (
                <div className="empty-state">Inga patienter matchade din sökning.</div>
              ) : (
                <div className="journal-list">
                  {patientResults.map((p) => (
                    <div key={p.id} className="journal-card">
                      <div className="card-top-row">
                        <h4 className="card-title">
                          {p.firstName} {p.lastName}
                        </h4>
                        <button
                          type="button"
                          className="btn-back"
                          onClick={() => onOpenPatient(p.id)}
                        >
                          Öppna journal &rarr;
                        </button>
                      </div>
                      <div className="card-footer">
                        <span><strong>Personnummer:</strong> {p.personnummer || 'Ej angivet'}</span>
                        <span><strong>Födelsedatum:</strong> {p.birthDate || 'Ej angivet'}</span>
                        {p.gender && <span><strong>Kön:</strong> {p.gender}</span>}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}
        </div>
      )}

      {/* MODE 2: Search Practitioners -> Patients & Encounters */}
      {mode === 'practitioners' && (
        <div>
          <div className="profile-card">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10, marginBottom: 12 }}>
              <h3 style={{ margin: 0 }}>👨‍⚕️ Sök läkare / vårdpersonal</h3>
              {currentUser.fhirId && (
                <button
                  type="button"
                  className="btn-back"
                  onClick={handleSelectSelf}
                >
                  Visa mina egna patienter &amp; besök
                </button>
              )}
            </div>
            <form onSubmit={handlePractitionerSearch} style={{ display: 'flex', gap: 10 }}>
              <input
                className="form-control"
                style={{ flex: 1 }}
                placeholder="Läkarens namn (t.ex. Viktor)"
                value={practitionerName}
                onChange={(e) => setPractitionerName(e.target.value)}
              />
              <button
                type="submit"
                className="btn-action"
                disabled={searchingPractitioners}
                style={{ whiteSpace: 'nowrap' }}
              >
                {searchingPractitioners ? 'Söker...' : 'Sök läkare'}
              </button>
            </form>
            {practitionerError && (
              <div className="error-banner" style={{ marginTop: 12, marginBottom: 0 }}>
                ⚠️ {practitionerError}
              </div>
            )}
          </div>

          {practitioners && (
            <div style={{ marginTop: 16 }}>
              {practitioners.length === 0 ? (
                <div className="empty-state">Inga läkare matchade din sökning.</div>
              ) : (
                <div className="journal-list">
                  {practitioners.map((doc) => (
                    <div key={doc.id} className="journal-card">
                      <div className="card-top-row" style={{ marginBottom: 0, alignItems: 'center' }}>
                        <div>
                          <h4 className="card-title">
                            {doc.firstName} {doc.lastName}
                          </h4>
                          <span className="code-tag" style={{ marginTop: 4, display: 'inline-block' }}>
                            ID: {doc.id}
                          </span>
                        </div>
                        <div style={{ display: 'flex', gap: 8 }}>
                          <button
                            type="button"
                            className="btn-back"
                            onClick={() => loadPractitionerPatients(doc)}
                          >
                            Patienter
                          </button>
                          <button
                            type="button"
                            className="btn-back"
                            onClick={() => loadPractitionerEncounters(doc, encounterDate)}
                          >
                            Vårdbesök
                          </button>
                        </div>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}

          {/* Selected practitioner details */}
          {selectedPractitioner && (
            <div className="profile-card" style={{ marginTop: 20 }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10, marginBottom: 14 }}>
                <h3 style={{ margin: 0 }}>
                  Vald läkare: {selectedPractitioner.firstName} {selectedPractitioner.lastName}
                </h3>
                <div style={{ display: 'flex', gap: 8 }}>
                  <button
                    type="button"
                    className={`btn-back ${practitionerSubTab === 'patients' ? 'editor-btn-active' : ''}`}
                    onClick={() => loadPractitionerPatients(selectedPractitioner)}
                  >
                    👥 Patienter
                  </button>
                  <button
                    type="button"
                    className={`btn-back ${practitionerSubTab === 'encounters' ? 'editor-btn-active' : ''}`}
                    onClick={() => loadPractitionerEncounters(selectedPractitioner, encounterDate)}
                  >
                    🏥 Vårdbesök
                  </button>
                </div>
              </div>

              {practitionerSubTab === 'encounters' && (
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    loadPractitionerEncounters(selectedPractitioner, encounterDate);
                  }}
                  style={{ display: 'flex', gap: 10, alignItems: 'center', marginBottom: 16, flexWrap: 'wrap' }}
                >
                  <input
                    type="date"
                    className="form-control"
                    style={{ width: 'auto' }}
                    value={encounterDate}
                    onChange={(e) => setEncounterDate(e.target.value)}
                  />
                  <button type="submit" className="btn-action" disabled={loadingDoctorData}>
                    Filtrera datum
                  </button>
                  {encounterDate && (
                    <button
                      type="button"
                      className="btn-back"
                      onClick={() => {
                        setEncounterDate('');
                        loadPractitionerEncounters(selectedPractitioner, '');
                      }}
                    >
                      Visa alla
                    </button>
                  )}
                </form>
              )}

              {loadingDoctorData ? (
                <p style={{ color: '#64748b', textAlign: 'center', padding: 20 }}>
                  Hämtar från HAPI FHIR...
                </p>
              ) : practitionerSubTab === 'patients' && doctorPatients ? (
                doctorPatients.length === 0 ? (
                  <div className="empty-state">Inga patienter hittades för denna läkare.</div>
                ) : (
                  <div className="journal-list">
                    <p style={{ fontSize: 13, color: '#64748b', margin: 0 }}>
                      Visar <strong>{doctorPatients.length}</strong> unika patient(er)
                    </p>
                    {doctorPatients.map((p) => (
                      <div key={p.id} className="journal-card">
                        <div className="card-top-row">
                          <h4 className="card-title">
                            {p.firstName} {p.lastName}
                          </h4>
                          <button
                            type="button"
                            className="btn-back"
                            onClick={() => onOpenPatient(p.id)}
                          >
                            Öppna journal &rarr;
                          </button>
                        </div>
                        <div className="card-footer">
                          <span><strong>Personnummer:</strong> {p.personnummer || 'Ej angivet'}</span>
                          <span><strong>Födelsedatum:</strong> {p.birthDate || 'Ej angivet'}</span>
                        </div>
                      </div>
                    ))}
                  </div>
                )
              ) : practitionerSubTab === 'encounters' && doctorEncounters ? (
                doctorEncounters.length === 0 ? (
                  <div className="empty-state">Inga vårdbesök hittades.</div>
                ) : (
                  <div className="journal-list">
                    <p style={{ fontSize: 13, color: '#64748b', margin: 0 }}>
                      Visar <strong>{doctorEncounters.length}</strong> vårdbesök
                    </p>
                    {doctorEncounters.map((enc) => (
                      <div key={enc.id} className="journal-card">
                        <div className="card-top-row">
                          <h4 className="card-title">{enc.type || 'Vårdbesök'}</h4>
                          <span className="status-badge status-active">{enc.classCode || enc.status}</span>
                        </div>
                        {enc.reason && (
                          <p style={{ fontSize: 13, color: '#475569', margin: '4px 0 8px 0' }}>
                            <strong>Orsak:</strong> {enc.reason}
                          </p>
                        )}
                        <div className="card-footer" style={{ flexWrap: 'wrap' }}>
                          <span><strong>Patient:</strong> {enc.patientName || enc.patientId}</span>
                          <span><strong>Start:</strong> {enc.periodStart || 'Okänt'}</span>
                          {enc.organizationName && <span><strong>Mottagning:</strong> {enc.organizationName}</span>}
                        </div>
                      </div>
                    ))}
                  </div>
                )
              ) : null}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
