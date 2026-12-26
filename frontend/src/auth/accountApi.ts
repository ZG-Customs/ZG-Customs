export const LOGIN_INTENT = "zg-customs:workshop-login";

export type Account = {
    id: number;
    role: "OWNER" | "MECHANIC" | "MANAGER" | "ADMIN" | null;
    status: "UNREGISTERED" | "PENDING" | "ACTIVE" | "DEACTIVATED";
    workshopId: number | null;
    contactEmail: string | null;
    name: string | null;
    contactDetails: string | null;
    specializations: string | null;
};
export type RequestRow = { id: number; name: string; status: string };

export async function read<T>(path: string, signal?: AbortSignal): Promise<T> {
    const response = await fetch(path, { signal });
    if (!response.ok) throw new Error(String(response.status));
    return response.json() as Promise<T>;
}

export async function write(path: string, body?: object, method = "POST") {
    const csrf = await read<{ headerName: string; token: string }>("/api/auth/csrf");
    const response = await fetch(path, {
        method,
        headers: { [csrf.headerName]: csrf.token, "Content-Type": "application/json" },
        body: body === undefined ? undefined : JSON.stringify(body),
    });
    if (!response.ok) throw new Error(String(response.status));
}

export async function logout() {
    await write("/api/auth/logout");
    sessionStorage.removeItem(LOGIN_INTENT);
}

export async function loadAccount() {
    try {
        return await read<Account>("/api/me");
    } catch (error) {
        if (error instanceof Error && error.message === "401") return null;
        throw error;
    }
}
