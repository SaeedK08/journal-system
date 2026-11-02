import { useState, useEffect } from 'react'
import './App.css'

function App() {
  const [message, setMessage] = useState<String>('Loading...')

  useEffect(() => {
    fetch('/api/ping')
    .then((res) => res.text())
    .then((data) => setMessage(data))
    .catch((err) => setMessage('Error: ' + err))
  })

  return (
    <main style={{ padding: '2rem', fontFamily: 'sans-serif' }}>                                                            
        <h1>Journal System</h1>                                                                                               
        <p>Backend status: <strong>{message}</strong></p>
    </main>
  )
}

export default App
