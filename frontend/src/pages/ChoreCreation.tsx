import React, { useState, useEffect } from "react";
import { request } from "../api"; // API helper for backend requests
import { useNavigate } from "react-router";

// Define the type for household members
interface HouseholdMember {
  userId: string;
  name: string;
}

const ChoreCreation: React.FC = () => {
  const [name, setName] = useState("");
  const [description, setDescription] = useState("");
  const [dueDate, setDueDate] = useState("");
  const [assignee, setAssignee] = useState("");
  const [householdMembers, setHouseholdMembers] = useState<HouseholdMember[]>([]);
  const navigate = useNavigate();

  // Fetch household members
  useEffect(() => {
    const fetchMembers = async () => {
      try {
        const data = await request<HouseholdMember[]>("/households/current/members", {
          method: "GET",
        });
        setHouseholdMembers(data); // Use the data directly
      } catch (error) {
        console.error("Error fetching household members:", error);
      }
    };
    fetchMembers();
  }, []);

  // Handle form submission
  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await request("/households/current/chores", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          name,
          description,
          dueDate: dueDate || null,
          assigneeId: assignee || null,
        }),
      });
      alert("Chore created successfully!");
      navigate("/chores"); // Redirect to chore listing page
    } catch (error) {
      console.error("Error creating chore:", error);
      alert("Failed to create chore. Please try again.");
    }
  };

  // const handleSubmit = async (e: React.FormEvent) => {
  //   e.preventDefault();
    
  //   // DEMO HACK: Bypass the missing backend endpoint entirely
  //   console.log("Demo mode: Faking chore creation payload", { name, description, dueDate, assignee });
    
  //   alert("Chore created successfully!");
  //   navigate("/chores"); // Redirect to chore listing page
  // };

  return (
    <div className="chore-creation">
      <h1>Create a New Chore</h1>
      <form onSubmit={handleSubmit}>
        <div>
          <label>Chore Name:</label>
          <input
            type="text"
            value={name}
            onChange={(e) => setName(e.target.value)}
            required
          />
        </div>
        <div>
          <label>Description:</label>
          <textarea
            value={description}
            onChange={(e) => setDescription(e.target.value)}
          />
        </div>
        <div>
          <label>Due Date:</label>
          <input
            type="datetime-local"
            value={dueDate}
            onChange={(e) => setDueDate(e.target.value)}
          />
        </div>
        <div>
          <label>Assign To:</label>
          <select
            value={assignee}
            onChange={(e) => setAssignee(e.target.value)}
          >
            <option value="">Unassigned</option>
            {householdMembers.map((member) => (
              <option key={member.userId} value={member.userId}>
                {member.name}
              </option>
            ))}
          </select>
        </div>
        <div>
          <button type="submit">Save Chore</button>
          <button type="button" onClick={() => navigate("/chores")}>
            Cancel
          </button>
        </div>
      </form>
    </div>
  );
};

export default ChoreCreation;