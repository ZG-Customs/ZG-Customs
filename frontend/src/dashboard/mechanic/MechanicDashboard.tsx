import { useEffect, useRef, useState } from "react";
import { ProfileForm } from "../../auth/ProfileSettings";
import {
  loadAccount,
  logout,
  read,
  workshopPages,
  type Account,
  type RequestRow,
} from "../../auth/WorkshopAccount";
import MechanicServices from "./MechanicServices";

type Session =
  | { state: "loading" | "error" }
  | { state: "ready"; account: Account };

export default function MechanicDashboard() {
  const [session, setSession] = useState<Session>({ state: "loading" });
  const [attempt, setAttempt] = useState(0);
  const [view, setView] = useState<"services" | "account">("services");
  const [signingOut, setSigningOut] = useState(false);
  const [logoutError, setLogoutError] = useState("");
  const logoutPending = useRef(false);

  useEffect(() => {
    let active = true;
    void loadAccount()
      .then((account) => {
        if (!active) return;
        if (account?.role !== "MECHANIC" || account.status !== "ACTIVE") {
          window.location.replace(workshopPages.MECHANIC);
          return;
        }
        setSession({ state: "ready", account });
      })
      .catch((failure: unknown) => {
        if (!active) return;
        if (failure instanceof Error && failure.message === "403") {
          window.location.replace(workshopPages.MECHANIC);
          return;
        }
        setSession({ state: "error" });
      });
    return () => {
      active = false;
    };
  }, [attempt]);

  async function signOut() {
    if (logoutPending.current) return;
    logoutPending.current = true;
    setSigningOut(true);
    setLogoutError("");
    try {
      await logout();
      window.location.replace(workshopPages.MECHANIC);
    } catch {
      setLogoutError("Odjava nije uspjela. Pokušajte ponovno.");
      logoutPending.current = false;
      setSigningOut(false);
    }
  }

  return (
    <div className="mechanic-dashboard">
      <header className="site-header dashboard-header">
        <a
          className="brand"
          href="/"
          aria-label="ZG Customs — početna stranica"
        >
          <span className="brand-mark">ZG</span>
          <span className="brand-name">CUSTOMS</span>
        </a>
        {session.state === "ready" && (
          <>
            <details className="dashboard-profile">
              <summary>
                Moj račun <span aria-hidden="true">⌄</span>
              </summary>
              <div className="dashboard-profile-menu">
                <button
                  type="button"
                  onClick={(event) => {
                    event.currentTarget
                      .closest("details")
                      ?.removeAttribute("open");
                    setView("account");
                  }}
                >
                  Moj račun
                </button>
                <button
                  type="button"
                  disabled={signingOut}
                  onClick={() => void signOut()}
                >
                  {signingOut ? "Odjava…" : "Odjava"}
                </button>
                {logoutError && <p role="alert">{logoutError}</p>}
              </div>
            </details>
          </>
        )}
      </header>
      <main className="page-content dashboard-content">
        {session.state === "loading" && <p role="status">Učitavanje računa…</p>}
        {session.state === "error" && (
          <div className="dashboard-card">
            <p role="alert">Podatke o računu nije moguće učitati.</p>
            <button
              className="dashboard-text-button"
              type="button"
              onClick={() => {
                setSession({ state: "loading" });
                setAttempt((value) => value + 1);
              }}
            >
              Pokušaj ponovno
            </button>
          </div>
        )}
        {session.state === "ready" && (
          <>
            <div hidden={view !== "services"}>
              <MechanicServices mechanicId={session.account.id} />
            </div>

            {view === "account" && (
              <>
                
                <MechanicProfile
                  account={session.account}
                  onSaved={(profile) =>
                    setSession({ state: "ready", account: profile })
                  }
                />

                <button
                  type="button"
                  className="dashboard-text-button"
                  onClick={() => setView("services")}
                >
                  ← Natrag na moje servise
                </button>
              </>
            )}
          </>
        )}
      </main>
    </div>
  );
}

function MechanicProfile({
  account,
  onSaved,
}: {
  account: Account;
  onSaved: (profile: Account) => void;
}) {
  const [membership, setMembership] = useState<RequestRow[]>();
  const [membershipError, setMembershipError] = useState(false);
  const [membershipAttempt, setMembershipAttempt] = useState(0);
  useEffect(() => {
    const controller = new AbortController();
    
    // api/me trenutno popunjava workshopId samo za voditelje, clanstvo mehanicara dohvacamo preko /api/onboarding/mine
    void read<RequestRow[]>("/api/onboarding/mine", controller.signal)
      .then((rows) => {
        if (!controller.signal.aborted) setMembership(rows);
      })
      .catch(() => {
        if (!controller.signal.aborted) setMembershipError(true);
      });
    return () => controller.abort();
  }, [membershipAttempt]);

  const currentMembership = membership?.find(
    ({ status }) => status === "ACCEPTED",
  );

  return (
    <>
      <div className="dashboard-welcome">
        <h1>Moj račun</h1>
      </div>
      <div className="mechanic-detail-grid">
        <section className="dashboard-card" aria-labelledby="profile-title">
          <h2 id="profile-title">Osobni podaci</h2>
          <ProfileForm account={account} onSaved={onSaved} />
        </section>
        <section className="dashboard-card" aria-labelledby="membership-title">
          <h2 id="membership-title">Autoservis</h2>
          {membershipError ? (
            <>
              <p role="alert">Članstvo nije moguće učitati.</p>
              <button
                className="dashboard-text-button"
                type="button"
                onClick={() => {
                  setMembershipError(false);
                  setMembershipAttempt((value) => value + 1);
                }}
              >
                Pokušaj ponovno
              </button>
            </>
          ) : membership ? (
            currentMembership ? (
              <p>{currentMembership.name} · Aktivno članstvo</p>
            ) : (
              <p>Nema aktivnog članstva.</p>
            )
          ) : (
            <p role="status">Učitavanje članstva…</p>
          )}
        </section>
      </div>
    </>
  );
}
