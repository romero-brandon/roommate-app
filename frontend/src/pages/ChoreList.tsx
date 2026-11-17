// import React, { useState, useEffect } from "react";
// import { request } from "../api";
// import { useNavigate } from "react-router";

// interface Chore {
//   id: string;
//   name: string;
//   description: string;
//   dueDate: string | null;
//   assigneeName: string | null;
//   completedAt: string | null;
// }

// const ChoreList: React.FC = () => {
//   const [chores, setChores] = useState<Chore[]>([]);
//   const navigate = useNavigate();

//   useEffect(() => {
//     const fetchChores = async () => {
//       try {
//         const data = await request<Chore[]>("/households/current/chores", {
//           method: "GET",
//         });
//         setChores(data);
//       } catch (error) {
//         console.error("Error fetching chores:", error);
//       }
//     };
//     fetchChores();
//   }, []);

//   return (
//     <div className="chore-list">
//       <h1>Household Chores</h1>
//       <button onClick={() => navigate("/chores/create")}>+ Create New Chore</button>
      
//       {chores.length === 0 ? (
//         <p>No chores found. Time to relax!</p>
//       ) : (
//         <ul>
//           {chores.map((chore) => (
//             <li key={chore.id} style={{ border: "1px solid #ccc", margin: "10px 0", padding: "10px" }}>
//               <h3>{chore.name}</h3>
//               {chore.description && <p>{chore.description}</p>}
//               <p><strong>Assigned to:</strong> {chore.assigneeName || "Unassigned"}</p>
//               <p><strong>Due:</strong> {chore.dueDate ? new Date(chore.dueDate).toLocaleString() : "No due date"}</p>
//               <p><strong>Status:</strong> {chore.completedAt ? "✅ Completed" : "⏳ Pending"}</p>
//             </li>
//           ))}
//         </ul>
//       )}
//     </div>
//   );
// };

// export default ChoreList;

import React, { useState, useEffect } from "react";
import { request } from "../api";
import { useNavigate } from "react-router";

interface Chore {
  id: string;
  name: string;
  description: string;
  dueDate: string | null;
  assigneeName: string | null;
  completedAt: string | null;
}

const ChoreList: React.FC = () => {
  const [chores, setChores] = useState<Chore[]>([]);
  const [showCompleted, setShowCompleted] = useState(false);
  const navigate = useNavigate();

  const fetchChores = async () => {
    try {
      const data = await request<Chore[]>("/households/current/chores", { method: "GET" });
      setChores(data);
    } catch (error) {
      console.error("Error fetching chores:", error);
    }
  };

  useEffect(() => {
    fetchChores();
  }, []);

  const handleResolve = async (choreId: string) => {
    try {
      await request(`/households/current/chores/${choreId}/complete`, { method: "PUT" });
      fetchChores(); // Instantly refresh the list to hide the resolved chore 
    } catch (error) {
      console.error("Error resolving chore:", error);
    }
  };

  const pendingChores = chores.filter(c => !c.completedAt);
  const completedChores = chores.filter(c => c.completedAt);
  const displayedChores = showCompleted ? completedChores : pendingChores;

  return (
    <div className="chore-list" style={{ maxWidth: "600px", margin: "0 auto", padding: "20px" }}>
      <h1 style={{ textAlign: "center" }}>Household Chores</h1>
      
      <div style={{ marginBottom: "20px", display: "flex", justifyContent: "space-between", alignItems: "center" }}>
        <button 
          onClick={() => navigate("/chores/create")}
          style={{ padding: "8px 16px", cursor: "pointer" }}
        >
          + Create New Chore
        </button>
        <select 
          value={showCompleted ? "completed" : "pending"} 
          onChange={(e) => setShowCompleted(e.target.value === "completed")}
          style={{ padding: "8px", borderRadius: "4px" }}
        >
          <option value="pending">Pending Chores</option>
          <option value="completed">Completed Chores</option>
        </select>
      </div>

      {displayedChores.length === 0 ? (
        <p style={{ textAlign: "center", color: "#888" }}>
          {showCompleted ? "No completed chores yet." : "No pending chores found. Time to relax!"}
        </p>
      ) : (
        <ul style={{ listStyle: "none", padding: 0 }}>
          {displayedChores.map((chore) => (
            <li key={chore.id} style={{ border: "1px solid #444", borderRadius: "8px", margin: "10px 0", padding: "15px", backgroundColor: "#222" }}>
              <h3 style={{ margin: "0 0 10px 0" }}>{chore.name}</h3>
              {chore.description && <p style={{ margin: "0 0 10px 0", color: "#ccc" }}>{chore.description}</p>}
              <p style={{ margin: "5px 0" }}><strong>Assigned to:</strong> {chore.assigneeName || "Unassigned"}</p>
              <p style={{ margin: "5px 0" }}><strong>Due:</strong> {chore.dueDate ? new Date(chore.dueDate).toLocaleString() : "No due date"}</p>
              <p style={{ margin: "5px 0" }}><strong>Status:</strong> {chore.completedAt ? "✅ Completed" : "⏳ Pending"}</p>
              
              {!chore.completedAt && (
                <button 
                  onClick={() => handleResolve(chore.id)}
                  style={{ marginTop: "15px", backgroundColor: "#4CAF50", color: "white", border: "none", padding: "8px 16px", cursor: "pointer", borderRadius: "4px", width: "100%" }}
                >
                  ✓ Resolve
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
};

export default ChoreList;