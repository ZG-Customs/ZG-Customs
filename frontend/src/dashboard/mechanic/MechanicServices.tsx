import { useEffect, useState } from "react";
import { read } from "../../auth/WorkshopAccount";

export default function MechanicServices({ mechanicId }: { mechanicId: number }) {
    const [state, setState] = useState<"loading" | "ready" | "error">("loading");
    const [attempt, setAttempt] = useState(0);

    useEffect(() => {
        const controller = new AbortController();
        // ruta na backendu trenutno nije podesena pa uvijek vraca error
        // TODO: implementirati prikaz servisa kada backend ruta bude funkcionalna
        const path = `/api/services?mechanicId=${mechanicId}&page=0&size=1`;
        void read<unknown>(path, controller.signal).then(() => {
            if (!controller.signal.aborted) setState("ready");
        }).catch(() => {
            if (!controller.signal.aborted) setState("error");
        });
        return () => controller.abort();
    }, [mechanicId, attempt]);

    function retry() {
        setState("loading");
        setAttempt((value) => value + 1);
    }

    return (
        <section aria-labelledby="mechanic-services-title">
            <div className="dashboard-welcome">
                <h1 id="mechanic-services-title">Moji servisi</h1>
            </div>
            {state === "loading" && <p role="status">Učitavanje dodijeljenih servisa…</p>}
            {state === "ready" && <p role="status">API za dodijeljene servise je dostupan.</p>}
            {state === "error" && (
                <div className="dashboard-card">
                    <p role="alert">Dodijeljene servise trenutačno nije moguće učitati.</p>
                    <button className="dashboard-text-button" type="button" onClick={retry}>Pokušaj ponovno</button>
                </div>
            )}
        </section>
    );
}
