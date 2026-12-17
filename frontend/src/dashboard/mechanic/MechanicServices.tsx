import { useEffect, useRef, useState } from "react";
import MechanicServiceDetail from "./MechanicServiceDetail";
import {
    getAssignedServices,
    serviceStatusLabels,
    type ServiceStatus,
    type ServiceSummary,
} from "./mechanicServicesApi";

export default function MechanicServices({
    mechanicId,
}: {
    mechanicId: number;
}) {
    const [services, setServices] = useState<ServiceSummary[]>();
    const [failed, setFailed] = useState(false);
    const [revision, setRevision] = useState(0);
    const [selectedId, setSelectedId] = useState<number>();
    const [status, setStatus] = useState<ServiceStatus | "">("");
    const [from, setFrom] = useState("");
    const [to, setTo] = useState("");
    const [order, setOrder] = useState<"earliest" | "latest">("earliest");
    const listHeading = useRef<HTMLHeadingElement>(null);
    const previousSelection = useRef<number>(undefined);

    useEffect(() => {
        if (selectedId !== undefined) return;
        const controller = new AbortController();
        void getAssignedServices(mechanicId, controller.signal)
            .then((result) => {
                if (!controller.signal.aborted) setServices(result);
            })
            .catch(() => {
                if (!controller.signal.aborted) setFailed(true);
            });
        return () => controller.abort();
    }, [mechanicId, revision, selectedId]);

    useEffect(() => {
        if (selectedId !== undefined) {
            previousSelection.current = selectedId;
        } else if (previousSelection.current !== undefined) {
            listHeading.current?.focus();
            previousSelection.current = undefined;
        }
    }, [selectedId]);

    function refreshList() {
        setServices(undefined);
        setFailed(false);
        setRevision((value) => value + 1);
    }

    if (selectedId !== undefined) {
        return (
            <MechanicServiceDetail
                key={selectedId}
                id={selectedId}
                onBack={() => {
                    setServices(undefined);
                    setFailed(false);
                    setSelectedId(undefined);
                }}
            />
        );
    }

    const invalidRange = from !== "" && to !== "" && from > to;
    const start = from ? Date.parse(`${from}T00:00:00`) : -Infinity;
    const end = to ? new Date(`${to}T00:00:00`) : null;
    if (end) end.setDate(end.getDate() + 1);
    const endTime = end?.getTime() ?? Infinity;
    const filtered = services
        ?.filter((service) => {
            if (status && service.status !== status) return false;
            if (!from && !to) return true;
            const appointment = Date.parse(service.scheduledAt);
            return appointment >= start && appointment < endTime;
        })
        .sort((left, right) => {
            const difference =
                Date.parse(left.scheduledAt) - Date.parse(right.scheduledAt);
            return (
                (order === "earliest" ? difference : -difference) || left.id - right.id
            );
        });

    return (
        <section aria-labelledby="mechanic-services-title">
            <div className="dashboard-welcome">
                <h1 id="mechanic-services-title" ref={listHeading} tabIndex={-1}>
                    Moji servisi
                </h1>
            </div>
            <div
                className="dashboard-card mechanic-filters"
                aria-label="Filtri i sortiranje servisa"
            >
                <label>
                    Status
                    <select
                        value={status}
                        onChange={(event) =>
                            setStatus(event.target.value as ServiceStatus | "")
                        }
                    >
                        <option value="">Svi statusi</option>
                        {Object.entries(serviceStatusLabels).map(([value, label]) => (
                            <option value={value} key={value}>
                                {label}
                            </option>
                        ))}
                    </select>
                </label>
                <label>
                    Termin od
                    <input
                        type="date"
                        value={from}
                        max={to || undefined}
                        onChange={(event) => setFrom(event.target.value)}
                    />
                </label>
                <label>
                    Termin do
                    <input
                        type="date"
                        value={to}
                        min={from || undefined}
                        onChange={(event) => setTo(event.target.value)}
                    />
                </label>
                <label>
                    Sortiraj po terminu
                    <select
                        value={order}
                        onChange={(event) =>
                            setOrder(event.target.value === "latest" ? "latest" : "earliest")
                        }
                    >
                        <option value="earliest">Najnoviji prvo</option>
                        <option value="latest">Najstariji prvo</option>
                    </select>
                </label>
            </div>
            {invalidRange && (
                <p role="alert">
                    Početni datum mora biti prije završnog ili na isti dan.
                </p>
            )}
            {failed ? (
                <div className="dashboard-card">
                    <p role="alert">
                        Dodijeljene servise trenutačno nije moguće učitati.
                    </p>
                    <button
                        className="dashboard-text-button"
                        type="button"
                        onClick={refreshList}
                    >
                        Pokušaj ponovno
                    </button>
                </div>
            ) : !filtered ? (
                <p role="status">Učitavanje dodijeljenih servisa…</p>
            ) : (
                !invalidRange &&
                (filtered.length === 0 ? (
                    <p role="status">
                        {status || from || to
                            ? "Nema servisa za odabrane filtre."
                            : "Nema dodijeljenih servisa."}
                    </p>
                ) : (
                    <ul className="dashboard-service-list mechanic-records">
                        {filtered.map((service) => {
                            const appointment = new Date(service.scheduledAt);
                            return (
                                <li key={service.id}>
                                    <button
                                        type="button"
                                        className="dashboard-card mechanic-service-link"
                                        onClick={() => setSelectedId(service.id)}
                                    >
                                        <span className="dashboard-card-heading">
                                            <span className="eyebrow">
                                                {service.vehicle.make} {service.vehicle.model} -{" "}
                                                {service.vehicle.registration}
                                            </span>
                                            <span
                                                className={
                                                    service.status === "IN_PROGRESS"
                                                        ? "dashboard-status dashboard-status-active"
                                                        : "dashboard-status"
                                                }
                                                data-status={service.status}
                                            >
                                                {serviceStatusLabels[service.status] ?? service.status}
                                            </span>
                                        </span>
                                        <strong>{service.serviceType.name}</strong>
                                        <span className="mechanic-service-date">
                                            {Number.isNaN(appointment.getTime())
                                                ? "Termin nije dostupan"
                                                : appointment.toLocaleString("hr-HR", {
                                                    dateStyle: "long",
                                                    timeStyle: "short",
                                                })}
                                        </span>
                                    </button>
                                </li>
                            );
                        })}
                    </ul>
                ))
            )}
        </section>
    );
}
