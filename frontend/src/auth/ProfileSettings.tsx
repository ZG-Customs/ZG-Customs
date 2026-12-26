import { useRef, useState, type FormEvent } from "react";
import { createPortal } from "react-dom";
import { LOGIN_INTENT, write, type Account } from "./accountApi";

type ProfileProps = {
  account: Account;
  onSaved: (profile: Account) => void;
};

export function ProfileForm({
  account, onSaved, onBusy,
}: ProfileProps & { onBusy?: (busy: boolean) => void }) {
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState<{ error: boolean; text: string }>();
  const savingRef = useRef(false);

  async function saveProfile(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (savingRef.current) return;
    const data = new FormData(event.currentTarget);
    const profile = {
      name: String(data.get("name")).trim(),
      contactEmail: String(data.get("contactEmail")).trim(),
      contactDetails: String(data.get("contactDetails")).trim(),
      ...(account.role === "MECHANIC"
        ? { specializations: String(data.get("specializations")).trim() }
        : {}),
    };
    if (!profile.name) {
      setMessage({ error: true, text: "Unesite ime." });
      return;
    }
    savingRef.current = true;
    setSaving(true);
    onBusy?.(true);
    setMessage(undefined);
    try {
      await write("/api/me", { ...profile, expectedAccountId: account.id }, "PATCH");
      onSaved({ ...account, ...profile });
      setMessage({ error: false, text: "Podaci su spremljeni." });
    } catch {
      setMessage({
        error: true,
        text: "Podatke nije moguće spremiti. Pokušajte ponovno.",
      });
    } finally {
      savingRef.current = false;
      setSaving(false);
      onBusy?.(false);
    }
  }

  return (
    <form
      className="profile-form"
      onChange={() => setMessage(undefined)}
      onSubmit={(event) => void saveProfile(event)}
    >
      <fieldset disabled={saving}>
        <label>
          Ime i prezime
          <input
            name="name"
            autoComplete="name"
            defaultValue={account.name ?? ""}
            required
            maxLength={150}
          />
        </label>
        <label>
          Kontaktni e-mail
          <input
            name="contactEmail"
            type="email"
            autoComplete="email"
            defaultValue={account.contactEmail ?? ""}
            maxLength={254}
          />
        </label>
        <label>
          Kontaktni podaci
          <textarea
            name="contactDetails"
            rows={3}
            defaultValue={account.contactDetails ?? ""}
            maxLength={300}
          />
        </label>
        {account.role === "MECHANIC" && (
          <label>
            Specijalizacije
            <textarea
              name="specializations"
              rows={3}
              defaultValue={account.specializations ?? ""}
              maxLength={500}
            />
          </label>
        )}
        <button className="dashboard-button dashboard-button-accent">
          {saving ? "Spremanje…" : "Spremi podatke"}
        </button>
      </fieldset>
      {message && (
        <p role={message.error ? "alert" : "status"}>{message.text}</p>
      )}
    </form>
  );
}

type ButtonProps = ProfileProps & { disabled: boolean; deletion?: boolean };

export function ProfileButton({ account, onSaved, disabled, deletion = false }: ButtonProps) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const title = deletion ? "Izbriši račun" : "Osobni podaci";

  async function deleteOwner(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy || account.role !== "OWNER") return;
    setBusy(true);
    setError("");
    try {
      await write("/api/me", { expectedAccountId: account.id, confirmed: true }, "DELETE");
    } catch {
      setError("Brisanje nije potvrđeno. Osvježite stranicu i provjerite račun.");
      setBusy(false);
      return;
    }
    sessionStorage.removeItem(LOGIN_INTENT);
    window.location.replace("/login/user");
  }

  return (
    <>
      <button
        type="button"
        className={deletion ? "dashboard-danger" : "dashboard-button"}
        disabled={disabled}
        aria-haspopup="dialog"
        onClick={(event) => {
          const menu = event.currentTarget.closest("details");
          if (menu) {
            menu.open = false;
            menu.querySelector("summary")?.focus();
          }
          setError("");
          setOpen(true);
          dialog.current?.showModal();
        }}
      >
        {title}
      </button>
      {createPortal(
        <dialog
          ref={dialog}
          className="dashboard-vehicle-modal profile-modal"
          aria-label={title}
          onCancel={(event) => { if (busy) event.preventDefault(); }}
          onClose={() => setOpen(false)}
        >
          <div className="dashboard-card-heading">
            <h2>{title}</h2>
            <button type="button" className="dashboard-text-button" disabled={busy}
              onClick={() => dialog.current?.close()}>
              {deletion ? "Odustani" : "Zatvori"}
            </button>
          </div>
          {open && (deletion ? (
            <form onSubmit={deleteOwner}>
              <p><strong>{account.name}</strong> {account.contactEmail}</p>
              <p>Odjavit ćemo vas i onemogućiti novu prijavu u ZG Customs.
                Podaci o računu, vozilima i servisima ostaju u bazi.
                Otvoreni termini ostaju na snazi. Vaš Google račun ostaje nepromijenjen.</p>
              <label>
                <input type="checkbox" required disabled={busy} /> Potvrđujem brisanje svojeg računa.
              </label>
              <button type="submit" className="dashboard-button dashboard-button-accent" disabled={busy}>
                {busy ? "Brisanje…" : "Potvrdi brisanje"}
              </button>
              {error && <p role="alert">{error}</p>}
            </form>
          ) : (
            <ProfileForm account={account} onSaved={onSaved} onBusy={setBusy} />
          ))}
        </dialog>,
        document.body,
      )}
    </>
  );
}
