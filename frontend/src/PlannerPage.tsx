import type { ReactNode } from "react";
import { Link } from "react-router";

type Props = {
    title: string;
    back?: { to: string; label: string };
    context?: string;
    actions?: ReactNode;
    narrow?: boolean;
    children: ReactNode;
};

export default function PlannerPage({ title, back, context, actions, narrow, children }: Props) {
    return (
        <main className="planner-page">
            <div className={narrow ? "planner-content planner-content--narrow" : "planner-content"}>
                {back && <Link className="planner-back" to={back.to}>{back.label}</Link>}
                <header className="planner-heading">
                    <div className="planner-heading-title">
                        <h1>{title}</h1>
                        {context && <p className="planner-context">{context}</p>}
                    </div>
                    {actions && <div className="planner-actions">{actions}</div>}
                </header>
                {children}
            </div>
        </main>
    );
}
