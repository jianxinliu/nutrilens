import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import App from './App'
import { installZoomLock } from './ui/app/lockZoom'
import './styles/theme.css'
import './styles/base.css'

installZoomLock()

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>
)
