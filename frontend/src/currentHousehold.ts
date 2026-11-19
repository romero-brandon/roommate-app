export type CurrentHousehold = { id: string; name: string };

const STORAGE_KEY = 'currentHousehold';

export function saveCurrentHousehold(household: CurrentHousehold) {
    try {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(household));
    } catch {
    }
}

export function loadCurrentHousehold(): CurrentHousehold | null {
    try {
        const saved = localStorage.getItem(STORAGE_KEY);
        if (!saved) {
            return null;
        }
        return JSON.parse(saved) as CurrentHousehold;
    } catch {
        return null;
    }
}

export function clearCurrentHousehold() {
    try {
        localStorage.removeItem(STORAGE_KEY);
    } catch {
    }
}
