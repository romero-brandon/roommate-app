import { Link } from "react-router";
import PlannerPage from "../PlannerPage";
import { useAuth } from "../auth";
import styles from "./HomePage.module.css";

const householdActions = [
    {
        to: "/households",
        title: "My households",
        description: "Find your chores and messages.",
        icon: <><path d="m3 10 9-7 9 7v11H3z" /><path d="M9 21v-7h6v7" /></>,
    },
    {
        to: "/household/create",
        title: "Create a household",
        description: "Set up a space for your roommates.",
        icon: <path d="M12 5v14M5 12h14" />,
    },
    {
        to: "/household/join",
        title: "Join a household",
        description: "Use an invite code from a roommate.",
        icon: <><circle cx="8" cy="15" r="4" /><path d="m11 12 8-8 2 2-2 2 1 1-2 2-1-1-4 4" /></>,
    },
];

export default function HomePage() {
    const { user } = useAuth();

    return (
        <PlannerPage title={user ? `Welcome home, ${user.username}` : "Welcome home"}>
            <nav className={styles.actions} aria-label="Household actions">
                {householdActions.map(({ to, title, description, icon }) => (
                    <Link key={to} className={styles.action} to={to}>
                        <span className={styles.icon}>
                            <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor"
                                strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                                {icon}
                            </svg>
                        </span>
                        <span className={styles.copy}>
                            <span className={styles.title}>{title}</span>
                            <span className={styles.description}>{description}</span>
                        </span>
                    </Link>
                ))}
            </nav>
        </PlannerPage>
    );
}
