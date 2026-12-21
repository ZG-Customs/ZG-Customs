import { useEffect, useRef, useState } from "react";
import type { SubmitEvent } from "react";
import {
    addOffer,
    addWorkLog,
    completeService,
    getOffers,
    getService,
    offerStatusLabels,
    serviceStatusLabels,
    startService,
    type Offer,
    type ServiceDetail,
} from "./mechanicServicesApi";

const currency = new Intl.NumberFormat("hr-HR", {
    style: "currency",
    currency: "EUR",
});

type Action = "status" | "work" | "offer";

const savedMessages: Record<Action, string> = {
    status: "Status je spremljen.",
    work: "Evidencija radova je spremljena.",
    offer: "Ponuda je spremljena.",
};

export default function MechanicServiceDetail({
    id,
    onBack,
}: {
    id: number;
    onBack: () => void;
}) {
    const [service, setService] = useState<ServiceDetail>();
    const [nextStatus, setNextStatus] = useState("");
    const [offers, setOffers] = useState<Offer[]>();
    const [serviceError, setServiceError] = useState(false);
    const [offerError, setOfferError] = useState(false);
    const [serviceRevision, setServiceRevision] = useState(0);
    const [offerRevision, setOfferRevision] = useState(0);
    const [refreshingService, setRefreshingService] = useState(true);
    const [refreshingOffers, setRefreshingOffers] = useState(true);
    const [saving, setSaving] = useState<Action>();
    const [feedback, setFeedback] = useState<{
        action: Action;
        error: boolean;
        text: string;
    }>();
    const savingRef = useRef(false);
    const heading = useRef<HTMLHeadingElement>(null);

    useEffect(() => {
        heading.current?.focus();
    }, []);

    useEffect(() => {
        const controller = new AbortController();
        void getService(id, controller.signal)
            .then((result) => {
                if (!controller.signal.aborted) setService(result);
            })
            .catch(() => {
                if (!controller.signal.aborted) setServiceError(true);
            })
            .finally(() => {
                if (!controller.signal.aborted) setRefreshingService(false);
            });
        return () => controller.abort();
    }, [id, serviceRevision]);

    useEffect(() => {
        const controller = new AbortController();
        void getOffers(id, controller.signal)
            .then((result) => {
                if (!controller.signal.aborted) setOffers(result);
            })
            .catch(() => {
                if (!controller.signal.aborted) setOfferError(true);
            })
            .finally(() => {
                if (!controller.signal.aborted) setRefreshingOffers(false);
            });
        return () => controller.abort();
    }, [id, offerRevision]);

    function reloadService() {
        setServiceError(false);
        setRefreshingService(true);
        setServiceRevision((revision) => revision + 1);
    }

    function reloadOffers() {
        setOfferError(false);
        setRefreshingOffers(true);
        setOfferRevision((revision) => revision + 1);
    }

    async function submit(action: Action, event: SubmitEvent<HTMLFormElement>) {
        event.preventDefault();
        if (savingRef.current || refreshingService || serviceError) return;
        const form = event.currentTarget;
        const data = new FormData(form);
        const text = (name: string) => String(data.get(name) ?? "").trim();
        const number = (name: string) => Number(text(name));
        let request: () => Promise<void>;
        let validation = "";
        let savedMessage = savedMessages[action];

        switch (action) {
            case "status":
                if (text("status") === "DONE" && service?.status === "IN_PROGRESS") {
                    if (!canComplete) {
                        validation =
                            "Za završetak servisa evidentirajte radove i utrošeno vrijeme.";
                    } else if (!text("finalNotes")) {
                        validation = "Unesite završne napomene.";
                    }
                    request = () =>
                        completeService(id, {
                            finalCost: number("finalCost"),
                            finalNotes: text("finalNotes"),
                        });
                    savedMessage = "Servis je završen.";
                } else {
                    if (
                        text("status") !== "IN_PROGRESS" ||
                        service?.status !== "PENDING" ||
                        !text("comment")
                    ) {
                        validation = "Odaberite novi status i unesite komentar.";
                    }
                    request = () => startService(id, text("comment"));
                }
                break;
            case "work":
                if (!text("worksAndParts"))
                    validation = "Opišite obavljene radove i ugrađene dijelove.";
                request = () =>
                    addWorkLog(id, {
                        worksAndParts: text("worksAndParts"),
                        minutesSpent: number("minutesSpent"),
                        notes: text("notes"),
                    });
                break;
            case "offer":
                if (!text("description")) validation = "Opišite dodatne radove.";
                request = () =>
                    addOffer(id, {
                        description: text("description"),
                        estimatedCost: number("estimatedCost"),
                    });
                break;
        }

        if (validation) {
            setFeedback({ action, error: true, text: validation });
            return;
        }

        savingRef.current = true;
        setSaving(action);
        setFeedback(undefined);
        try {
            await request();
            form.reset();
            if (action === "status") setNextStatus("");
            setFeedback({ action, error: false, text: savedMessage });
            if (action === "offer") reloadOffers();
            else reloadService();
        } catch {
            setFeedback({
                action,
                error: true,
                text: "Promjenu nije moguće spremiti. Pokušajte ponovno.",
            });
        } finally {
            savingRef.current = false;
            setSaving(undefined);
        }
    }

    function actionFeedback(action: Action) {
        return (
            feedback?.action === action &&
            feedback.error && <p role="alert">{feedback.text}</p>
        );
    }

    const appointment = service ? new Date(service.scheduledAt) : null;
    const actionsDisabled =
        saving !== undefined || refreshingService || serviceError;
    const canComplete =
        service?.workLogs.some(
            (log) => log.worksAndParts.trim() && log.minutesSpent > 0,
        ) ?? false;

    return (
        <section aria-labelledby="mechanic-job-title">
            <button
                type="button"
                className="dashboard-text-button"
                onClick={onBack}
                disabled={saving !== undefined}
            >
                ← Svi dodijeljeni servisi
            </button>
            <div className="dashboard-welcome">
                <h1 id="mechanic-job-title" ref={heading} tabIndex={-1}>
                    {service?.serviceType.name ?? "Detalji servisa"}
                </h1>
                {service && (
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
                )}
            </div>
            {feedback && !feedback.error && <p role="status">{feedback.text}</p>}
            {refreshingService && <p role="status">Učitavanje podataka o servisu…</p>}
            {serviceError && (
                <div className="dashboard-card">
                    <p role="alert">Podatke o servisu nije moguće učitati.</p>
                    <button
                        type="button"
                        className="dashboard-text-button"
                        onClick={reloadService}
                    >
                        Pokušaj ponovno
                    </button>
                </div>
            )}
            {service && (
                <div className="mechanic-detail-grid">
                    <section
                        className="dashboard-card"
                        aria-labelledby="appointment-title"
                    >
                        <h2 id="appointment-title">Vozilo i termin</h2>
                        <dl className="mechanic-facts">
                            <dt>Vozilo</dt>
                            <dd>
                                {service.vehicle.make} {service.vehicle.model}
                            </dd>
                            <dt>Registracija</dt>
                            <dd>{service.vehicle.registration}</dd>
                            <dt>Godina proizvodnje</dt>
                            <dd>{service.vehicle.productionYear}</dd>
                            <dt>Kilometraža</dt>
                            <dd>{service.vehicle.mileage.toLocaleString("hr-HR")} km</dd>
                            <dt>Vrsta usluge</dt>
                            <dd>{service.serviceType.name}</dd>
                            <dt>Zakazani termin</dt>
                            <dd>
                                {appointment && !Number.isNaN(appointment.getTime())
                                    ? appointment.toLocaleString("hr-HR", {
                                        dateStyle: "long",
                                        timeStyle: "short",
                                    })
                                    : "Termin nije dostupan"}
                            </dd>
                        </dl>
                        {service.status === "DONE" && (
                            <dl className="mechanic-facts">
                                <dt>Konačni trošak</dt>
                                <dd>
                                    {service.finalCost === null
                                        ? "—"
                                        : currency.format(service.finalCost)}
                                </dd>
                                <dt>Završne napomene</dt>
                                <dd className="mechanic-multiline">
                                    {service.finalNotes || "—"}
                                </dd>
                            </dl>
                        )}
                    </section>
                    <section className="dashboard-card" aria-labelledby="status-title">
                        <h2 id="status-title">Status servisa</h2>
                        {service.statusChanges.length === 0 ? (
                            <p>Nema evidentiranih promjena.</p>
                        ) : (
                            <ul className="mechanic-records mechanic-entry-list">
                                {service.statusChanges.map((change) => (
                                    <li key={change.id}>
                                        <strong>
                                            {serviceStatusLabels[change.fromStatus]} →{" "}
                                            {serviceStatusLabels[change.toStatus]}
                                        </strong>
                                        {change.comment && (
                                            <p className="mechanic-multiline">{change.comment}</p>
                                        )}
                                    </li>
                                ))}
                            </ul>
                        )}
                        {(service.status === "PENDING" ||
                            service.status === "IN_PROGRESS") && (
                                <form
                                    className="mechanic-form"
                                    onSubmit={(event) => void submit("status", event)}
                                >
                                    <fieldset disabled={actionsDisabled}>
                                        <label>
                                            Novi status
                                            <select
                                                name="status"
                                                value={nextStatus}
                                                required
                                                onChange={(event) =>
                                                    setNextStatus(event.currentTarget.value)
                                                }
                                            >
                                                <option value="" disabled>
                                                    Odaberite novi status
                                                </option>
                                                {service.status === "PENDING" ? (
                                                    <option value="IN_PROGRESS">
                                                        {serviceStatusLabels.IN_PROGRESS}
                                                    </option>
                                                ) : (
                                                    <option value="DONE">{serviceStatusLabels.DONE}</option>
                                                )}
                                            </select>
                                        </label>
                                        {nextStatus === "IN_PROGRESS" && (
                                            <label>
                                                Komentar
                                                <textarea name="comment" rows={3} required />
                                            </label>
                                        )}
                                        {nextStatus === "DONE" && (
                                            <>
                                                {!canComplete && (
                                                    <p>
                                                        Za završetak servisa evidentirajte radove i utrošeno
                                                        vrijeme.
                                                    </p>
                                                )}
                                                <label>
                                                    Konačni trošak (€)
                                                    <input
                                                        name="finalCost"
                                                        type="number"
                                                        min={0}
                                                        step="0.01"
                                                        required
                                                    />
                                                </label>
                                                <label>
                                                    Završne napomene
                                                    <textarea name="finalNotes" rows={3} required />
                                                </label>
                                            </>
                                        )}
                                        <button
                                            className="dashboard-button dashboard-button-accent"
                                            disabled={
                                                nextStatus === "" ||
                                                (nextStatus === "DONE" && !canComplete)
                                            }
                                        >
                                            {saving === "status" ? "Spremanje…" : "Promijeni status"}
                                        </button>
                                    </fieldset>
                                    {actionFeedback("status")}
                                </form>
                            )}
                    </section>
                    <section className="dashboard-card" aria-labelledby="work-title">
                        <h2 id="work-title">Evidencija radova</h2>
                        {service.workLogs.length === 0 ? (
                            <p>Nema evidentiranih radova.</p>
                        ) : (
                            <>
                                <p>
                                    Ukupno vrijeme{" "}
                                    <strong>
                                        {service.workLogs.reduce(
                                            (sum, log) => sum + log.minutesSpent,
                                            0,
                                        )}{" "}
                                        min
                                    </strong>
                                </p>
                                <ul className="mechanic-records mechanic-entry-list">
                                    {service.workLogs.map((log) => (
                                        <li key={log.id}>
                                            <strong>{log.minutesSpent} min</strong>
                                            <p className="mechanic-multiline">{log.worksAndParts}</p>
                                            {log.notes && (
                                                <p className="mechanic-multiline">{log.notes}</p>
                                            )}
                                        </li>
                                    ))}
                                </ul>
                            </>
                        )}
                        {service.status === "IN_PROGRESS" && (
                            <form
                                className="mechanic-form"
                                onSubmit={(event) => void submit("work", event)}
                            >
                                <fieldset disabled={actionsDisabled}>
                                    <label>
                                        Obavljeni radovi i ugrađeni dijelovi
                                        <textarea name="worksAndParts" rows={4} required />
                                    </label>
                                    <label>
                                        Utrošeno vrijeme (min)
                                        <input
                                            name="minutesSpent"
                                            type="number"
                                            min={1}
                                            step={1}
                                            required
                                        />
                                    </label>
                                    <label>
                                        Dodatne napomene
                                        <textarea name="notes" rows={3} />
                                    </label>
                                    <button className="dashboard-button dashboard-button-accent">
                                        {saving === "work" ? "Spremanje…" : "Dodaj zapis"}
                                    </button>
                                </fieldset>
                                {actionFeedback("work")}
                            </form>
                        )}
                    </section>
                    <section className="dashboard-card" aria-labelledby="offers-title">
                        <div className="dashboard-section-heading">
                            <h2 id="offers-title">Dodatni radovi</h2>
                            {offers && !offerError && (
                                <button
                                    type="button"
                                    className="dashboard-text-button"
                                    onClick={reloadOffers}
                                    disabled={refreshingOffers || saving !== undefined}
                                >
                                    Osvježi ponude
                                </button>
                            )}
                        </div>
                        {refreshingOffers && <p role="status">Učitavanje ponuda…</p>}
                        {offerError && (
                            <>
                                <p role="alert">Ponude nije moguće učitati.</p>
                                <button
                                    type="button"
                                    className="dashboard-text-button"
                                    onClick={reloadOffers}
                                >
                                    Pokušaj ponovno
                                </button>
                            </>
                        )}
                        {offers &&
                            (offers.length === 0 ? (
                                <p>Nema ponuda za dodatne radove.</p>
                            ) : (
                                <ul className="mechanic-records mechanic-entry-list">
                                    {offers.map((offer) => (
                                        <li key={offer.id}>
                                            <div className="dashboard-card-heading">
                                                <strong>{currency.format(offer.estimatedCost)}</strong>
                                                <span
                                                    className="dashboard-status"
                                                    data-status={offer.status}
                                                >
                                                    {offerStatusLabels[offer.status] ?? offer.status}
                                                </span>
                                            </div>
                                            <p className="mechanic-multiline">{offer.description}</p>
                                        </li>
                                    ))}
                                </ul>
                            ))}
                        {service.status === "IN_PROGRESS" && (
                            <form
                                className="mechanic-form"
                                onSubmit={(event) => void submit("offer", event)}
                            >
                                <fieldset
                                    disabled={actionsDisabled || refreshingOffers || offerError}
                                >
                                    <label>
                                        Opis dodatnih radova
                                        <textarea name="description" rows={4} required />
                                    </label>
                                    <label>
                                        Procijenjena cijena (€)
                                        <input
                                            name="estimatedCost"
                                            type="number"
                                            min={0}
                                            step="0.01"
                                            required
                                        />
                                    </label>
                                    <button className="dashboard-button dashboard-button-accent">
                                        {saving === "offer"
                                            ? "Spremanje…"
                                            : "Predloži dodatne radove"}
                                    </button>
                                </fieldset>
                                {actionFeedback("offer")}
                            </form>
                        )}
                    </section>
                </div>
            )}
        </section>
    );
}
