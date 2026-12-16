import { BrowserRouter, Route, Routes } from 'react-router'
import { AuthProvider } from './auth/AuthProvider'
import { RequireAuth } from './auth/RequireAuth'
import { Header } from './components/Header'
import { CheckoutCancelPage } from './pages/CheckoutCancelPage'
import { CheckoutSuccessPage } from './pages/CheckoutSuccessPage'
import { CatalogPage } from './pages/CatalogPage'
import { LoginPage } from './pages/LoginPage'
import { MyCardsPage } from './pages/MyCardsPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { PrivacyPage } from './pages/PrivacyPage'
import { AccountDeletedPage } from './pages/AccountDeletedPage'
import { RedeemPage } from './pages/RedeemPage'
import { RegisterPage } from './pages/RegisterPage'
import './App.css'

function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <Header />
        <main className="app">
          <Routes>
            <Route path="/" element={<CatalogPage />} />
            <Route path="/login" element={<LoginPage />} />
            <Route path="/register" element={<RegisterPage />} />
            <Route
              path="/my-cards"
              element={
                <RequireAuth>
                  <MyCardsPage />
                </RequireAuth>
              }
            />
            <Route
              path="/redeem"
              element={
                <RequireAuth>
                  <RedeemPage />
                </RequireAuth>
              }
            />
            <Route
              path="/my-data"
              element={
                <RequireAuth>
                  <PrivacyPage />
                </RequireAuth>
              }
            />
            <Route path="/account-deleted" element={<AccountDeletedPage />} />
            <Route
              path="/checkout/success"
              element={
                <RequireAuth>
                  <CheckoutSuccessPage />
                </RequireAuth>
              }
            />
            <Route path="/checkout/cancel" element={<CheckoutCancelPage />} />
            <Route path="*" element={<NotFoundPage />} />
          </Routes>
        </main>
      </AuthProvider>
    </BrowserRouter>
  )
}

export default App
