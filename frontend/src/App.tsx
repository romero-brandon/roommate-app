import { BrowserRouter, Routes, Route, Navigate } from "react-router";
import { AuthProvider } from "./auth";
import RequireAuth from "./RequireAuth";
import LoginPage from "./pages/LoginPage";
import RegisterPage from "./pages/RegisterPage";
import HomePage from "./pages/HomePage";
import HouseholdCreationPage from "./pages/HouseholdCreationPage";
import HouseholdHome from "./pages/HouseholdHome";
import ChoreCreation from "./pages/ChoreCreation"; 
import ChoreList from "./pages/ChoreList"; // 1. Import the new page

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route element={<RequireAuth />}>
            <Route path="/home" element={<HomePage />} />
            <Route path="/household/create" element={<HouseholdCreationPage />} />
            <Route path="/household/:householdId" element={<HouseholdHome />} />
            <Route path="/chores/create" element={<ChoreCreation />} />
            <Route path="/chores" element={<ChoreList />} /> {/* 2. Add the route here */}
          </Route>
          <Route path="*" element={<Navigate to="/home" replace />} />
        </Routes>
      </AuthProvider>
    </BrowserRouter>
  );
}