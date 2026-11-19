import { useEffect, useState } from 'react';
import { Outlet, useNavigate } from 'react-router';
import { useAuth } from './auth';
import { clearCurrentHousehold, loadCurrentHousehold, type CurrentHousehold } from './currentHousehold';
import './AppShell.css';

export function PersonIcon() {
    return (
        <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor"
            strokeWidth="1.6" strokeLinecap="round" aria-hidden="true">
            <circle cx="12" cy="8.5" r="3.5" />
            <path d="M5 20c1.2-3.6 3.8-5.5 7-5.5s5.8 1.9 7 5.5" />
        </svg>
    );
}

export default function AppShell() {
    const { user, logout } = useAuth();
    const navigate = useNavigate();
    const [sidebarOpen, setSidebarOpen] = useState(false);
    const [currentHousehold, setCurrentHousehold] = useState<CurrentHousehold | null>(null);

    useEffect(() => {
        if (!sidebarOpen) {
            return;
        }
        function handleKeyDown(event: KeyboardEvent) {
            if (event.key === 'Escape') {
                setSidebarOpen(false);
            }
        }
        window.addEventListener('keydown', handleKeyDown);
        return () => window.removeEventListener('keydown', handleKeyDown);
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

    let householdLabel = 'No household selected';
    if (currentHousehold) {
        householdLabel = currentHousehold.name;
    }

    return (
        <div className="app-shell">
            <button type="button" className="account-button" aria-label="Open account menu" onClick={openSidebar}>
                <PersonIcon />
            </button>

            <Outlet />

            {sidebarOpen && (
                <>
                    <div className="sidebar-backdrop" onClick={closeSidebar} />
                    <aside className="account-sidebar" role="dialog" aria-modal="true" aria-label="Your account">
                        <div className="sidebar-header">
                            <button type="button" className="sidebar-close" onClick={closeSidebar}>
                                Close <span aria-hidden="true">×</span>
                            </button>
                        </div>

                        <nav className="sidebar-nav">
                            <button type="button" className="sidebar-link" onClick={() => goTo('/households')}>
                                My Households
                            </button>
                            <button type="button" className="sidebar-link" onClick={goToChores}>
                                Chores List
                            </button>
                        </nav>

                        <div className="sidebar-footer">
                            <p className="sidebar-household">{householdLabel}</p>
                            <div className="sidebar-user">
                                <span className="avatar"><PersonIcon /></span>
                                <span className="sidebar-username">{user?.username}</span>
                                <button type="button" className="logout-button" onClick={handleLogout}>
                                    Logout
                                </button>
                            </div>
                        </div>
                    </aside>
                </>
            )}
        </div>
    );
}
