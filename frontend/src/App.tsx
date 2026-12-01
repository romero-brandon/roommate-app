import { BrowserRouter, Routes, Route, Navigate } from "react-router";
import { AuthProvider } from "./auth";
import RequireAuth from "./RequireAuth";
import LoginPage from "./pages/LoginPage";
import RegisterPage from "./pages/RegisterPage";
import HomePage from "./pages/HomePage";
import HouseholdListPage from "./pages/HouseholdListPage";
import HouseholdCreationPage from "./pages/HouseholdCreationPage";
import HouseholdHome, { HouseholdLayout } from "./pages/HouseholdHome";
import HouseholdSettings from "./pages/HouseHoldSettings";
import MessageBoard from "./pages/MessageBoard";
import ChoreCreation from "./pages/ChoreCreation"; 
import ChoreList from "./pages/ChoreList";
import JoinHouseholdPage from "./pages/JoinHouseholdPage";
import AppShell from "./AppShell";

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route element={<RequireAuth />}>
            <Route element={<AppShell />}>
              <Route path="/home" element={<HomePage />} />
              <Route path="/households" element={<HouseholdListPage />} />
              <Route path="/household/create" element={<HouseholdCreationPage />} />
              <Route path="/household/:householdId" element={<HouseholdLayout />}>
                <Route index element={<HouseholdHome />} />
                <Route path="settings" element={<HouseholdSettings />} />
                <Route path="message-board" element={<MessageBoard />} />
              </Route>
              <Route path="/household/:householdId/chores/create" element={<ChoreCreation />} />
              <Route path="/household/:householdId/chores" element={<ChoreList />} />
              <Route path="/chores/create" element={<ChoreCreation />} />
              <Route path="/chores" element={<ChoreList />} /> 
              <Route path="/household/join" element={<JoinHouseholdPage />} />
            </Route>
          </Route>
          <Route path="*" element={<Navigate to="/home" replace />} />
        </Routes>
      </AuthProvider>
    </BrowserRouter>
  );
}
