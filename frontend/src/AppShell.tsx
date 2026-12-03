import { useEffect, useRef, useState } from 'react';
import { Outlet, useNavigate } from 'react-router';
import { useAuth } from './auth';
import { clearCurrentHousehold, loadCurrentHousehold, type CurrentHousehold } from './currentHousehold';
import './AppShell.css';

export default function AppShell() {
    const { user, logout } = useAuth();
    const navigate = useNavigate();
    const [sidebarOpen, setSidebarOpen] = useState(false);
    const [currentHousehold, setCurrentHousehold] = useState<CurrentHousehold | null>(null);

    const sidebar = useRef<HTMLDialogElement>(null);

    useEffect(() => {
        if (sidebarOpen) {
            sidebar.current?.showModal();
        } else {
            sidebar.current?.close();
        }
    }, [sidebarOpen]);

    function openSidebar() {
        setCurrentHousehold(loadCurrentHousehold());
        setSidebarOpen(true);
    }

    function closeSidebar() {
        setSidebarOpen(false);
    }

    function goTo(path: string) {
        setSidebarOpen(false);
        navigate(path);
    }

    function goToChores() {
        if (currentHousehold) {
            goTo(`/household/${currentHousehold.id}/chores`);
        } else {
            goTo('/chores');
        }
    }

    async function handleLogout() {
        setSidebarOpen(false);
        clearCurrentHousehold();
        await logout();
        navigate('/login', { replace: true });
    }

    return (
        <div className="app-shell">
            <button type="button" className="account-button" aria-haspopup="dialog" aria-expanded={sidebarOpen}
                onClick={openSidebar}>Account</button>
            <Outlet />

            <dialog ref={sidebar} className="account-sidebar" aria-labelledby="account-heading"
                onCancel={event => { event.preventDefault(); closeSidebar(); }}
                onClick={event => { if (event.target === event.currentTarget) closeSidebar(); }}>
                <div className="sidebar-content">
                    <header className="sidebar-header">
                        <h2 id="account-heading">Your account</h2>
                        <button type="button" className="sidebar-close" onClick={closeSidebar}>Close</button>
                    </header>
                    <nav className="sidebar-nav" aria-label="Account navigation">
                        <button type="button" className="sidebar-link" onClick={() => goTo('/home')}>Home</button>
                        <button type="button" className="sidebar-link" onClick={() => goTo('/households')}>My households</button>
                        <button type="button" className="sidebar-link" onClick={goToChores}>Chores list</button>
                    </nav>
                    <footer className="sidebar-footer">
                        <div>
                            <strong>{user?.username}</strong>
                            <p>{currentHousehold?.name ?? 'No household selected'}</p>
                        </div>
                        <button type="button" className="logout-button" onClick={handleLogout}>Log out</button>
                    </footer>
                </div>
            </dialog>
        </div>
    );
}
