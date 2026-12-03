import type { Member } from "../chores";

type Props = {
  members: Member[];
  selected: string[];
  onChange: (selected: string[]) => void;
};

export default function RotationMembers({ members, selected, onChange }: Props) {
  function move(index: number, offset: number) {
    const order = [...selected];
    [order[index], order[index + offset]] = [order[index + offset], order[index]];
    onChange(order);
  }

  return (
    <fieldset>
      <legend>Rotation order</legend>
      <ol>
        {selected.map((id, index) => {
          const name = members.find((member) => member.userId === id)?.name;
          return (
            <li key={id}>
              {name}
              <div className="chore-actions">
                <button className="planner-secondary" type="button" disabled={index === 0} onClick={() => move(index, -1)}
                  aria-label={`Move ${name} earlier`}>↑</button>
                <button className="planner-secondary" type="button" disabled={index === selected.length - 1} onClick={() => move(index, 1)}
                  aria-label={`Move ${name} later`}>↓</button>
                <button className="planner-secondary" type="button" onClick={() => onChange(selected.filter((item) => item !== id))}
                  aria-label={`Remove ${name} from rotation`}>Remove</button>
              </div>
            </li>
          );
        })}
      </ol>
      <label className="planner-field">
        Add a rotation member
        <select value="" onChange={(event) => onChange([...selected, event.target.value])}>
          <option value="" disabled>Choose a member</option>
          {members.filter((member) => !selected.includes(member.userId)).map((member) => (
            <option key={member.userId} value={member.userId}>{member.name}</option>
          ))}
        </select>
      </label>
    </fieldset>
  );
}
