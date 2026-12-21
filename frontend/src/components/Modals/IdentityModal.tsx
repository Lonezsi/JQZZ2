import React, { useEffect, useLayoutEffect, useRef, useState } from "react";
import axios from "axios";
import type { User } from "../../types";
import { useAuth } from "../../contexts/AuthContext";
import { userService } from "../../services/userService";
import { errorMessage } from "../../services/api";
import { avatarSeed, guestName } from "../../utils/guestName";
import { Avatar } from "../common/Avatar";
import { ImagePicker } from "./ImagePicker";
import type { PresenceState } from "../../hooks/usePresence";
import { SettingsPanel } from "../Stash/SettingsPanel";
import { GoogleButton, useGoogleEnabled } from "../common/GoogleButton";
import { GoogleAccount } from "../common/GoogleAccount";
import { FoyerAccount } from "../common/FoyerAccount";
import { SecretId } from "../common/SecretId";
import { Glyph } from "../common/Glyph";
import { useEscape } from "../../hooks/useEscape";
import { useArmed } from "../../hooks/useArmed";

interface IdentityModalProps {
  state?: PresenceState;
  current: User | null;
  onSave: (user: User) => void;
  onClose: () => void;
  /** drawn in the page instead of over it: the "you" tab of your profile */
  inline?: boolean;
}

export const IdentityModal: React.FC<IdentityModalProps> = ({
  state = "open",
  current,
  onSave,
  onClose,
  inline = false,
}) => {
  // Esc closes it, wherever it was opened from
  useEscape(!inline && state === "open", onClose);
  const { updateUser, register, login, logout } = useAuth();
  const del = useArmed();
  const [name, setName] = useState(current?.name ?? "");
  const [handle, setHandle] = useState(current?.handle ?? "");
  const [email, setEmail] = useState(current?.email ?? "");
  const [profilePictureUrl, setProfilePictureUrl] = useState(
    current?.profilePictureUrl ?? "",
  );
  const [loading, setLoading] = useState(false);
  const [showLogin, setShowLogin] = useState(false);
  const [loginId, setLoginId] = useState("");
  const [peek, setPeek] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // the card has two faces, you and settings: switching slides the content
  // across and the card's height glides to the new one
  const [view, setView] = useState<"you" | "settings">("you");
  const body = useRef<HTMLDivElement>(null);
  const before = useRef<number | null>(null);
  const turned = useRef(false);
  const turn = (next: "you" | "settings") => {
    before.current = body.current?.offsetHeight ?? null;
    turned.current = true;
    setError(null);
    setView(next);
  };
  useLayoutEffect(() => {
    const el = body.current;
    const from = before.current;
    before.current = null;
    if (
      !el ||
      from == null ||
      window.matchMedia("(prefers-reduced-motion: reduce)").matches
    )
      return;
    const to = el.offsetHeight;
    if (Math.abs(to - from) < 2) return;
    el.animate([{ height: `${from}px` }, { height: `${to}px` }], {
      duration: 380,
      easing: "cubic-bezier(0.22, 1, 0.36, 1)",
    });
  }, [view]);

  const handleSave = async () => {
    if (!name.trim()) return;
    setLoading(true);
    setError(null);
    try {
      if (!current) {
        const user = await register(name.trim());
        if (user) onSave(user);
      } else {
        const updates: Partial<User> = {};
        if (name !== current.name) updates.name = name;
        if (handle !== current.handle && handle.trim())
          updates.handle = handle.trim();
        if (email !== current.email) updates.email = email;
        if (profilePictureUrl !== current.profilePictureUrl)
          updates.profilePictureUrl = profilePictureUrl;

        if (Object.keys(updates).length > 0) {
          await userService.update(current.id, updates);
        }
        const updated = { ...current, ...updates };
        updateUser(updated);
        onSave(updated);
      }
    } catch (err) {
      setError(`couldn't save: ${errorMessage(err)}`);
    } finally {
      setLoading(false);
    }
  };

  // Google, when logging in or starting fresh: signs into whatever account
  // that Google account has (tying a guest account is GoogleAccount's job)
  const googleOn = useGoogleEnabled();
  const withGoogle = async (credential: string) => {
    setLoading(true);
    setError(null);
    try {
      const res = await userService.googleLogin(credential);
      onSave(await login(res.data.loginKey ?? ""));
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setLoading(false);
    }
  };
  // tying to Google may hand over a real name and email: show them, so Save
  // doesn't put the old ones back
  const linked = !!current?.googleLinked;
  useEffect(() => {
    if (!linked || !current) return;
    setName(current.name);
    setEmail(current.email ?? "");
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [linked]);

  const handleLogin = async () => {
    if (!loginId.trim()) return;
    setLoading(true);
    setError(null);
    try {
      const user = await login(loginId.trim());
      onSave(user);
    } catch (err) {
      setError(
        axios.isAxiosError(err) && err.response?.status === 404
          ? "no account has that login key."
          : `couldn't log in: ${errorMessage(err)}`,
      );
    } finally {
      setLoading(false);
    }
  };

  const handleLogout = async () => {
    setLoading(true);
    setError(null);
    try {
      await logout();
      const newUser = await register(guestName());
      onSave(newUser);
      onClose();
    } catch (err) {
      setError(`couldn't log out: ${errorMessage(err)}`);
    } finally {
      setLoading(false);
    }
  };

  const handleDeleteAccount = async () => {
    if (!current) return;
    if (!del.press()) return;
    setLoading(true);
    setError(null);
    try {
      await userService.delete(current.id);
      const newUser = await register(guestName());
      onSave(newUser);
    } catch (err) {
      setError(`couldn't delete it: ${errorMessage(err)}`);
    } finally {
      setLoading(false);
    }
  };

  const card = (
    <div
      className={`jqzz-modal jqzz-holo jqzz-identity-card${inline ? " inline" : ""}`}
      data-state={inline ? "open" : state}
      role={inline ? "region" : "dialog"}
      aria-modal={inline ? undefined : true}
      aria-labelledby="jqzz-identity-title"
      onClick={(e) => e.stopPropagation()}
    >
      <div className="jqzz-holo-dots" aria-hidden="true" />
      <div className="jqzz-holo-dust" aria-hidden="true" />
      <div className="jqzz-modal-head">
        <h3 id="jqzz-identity-title" className="jqzz-chroma">
          {view === "settings"
            ? "settings"
            : showLogin
              ? "log in"
              : current
                ? "you"
                : "new account"}
        </h3>
        {/* out of focus until you look at it */}
        {handle && !showLogin && view === "you" && (
          <span className="jqzz-handle-glow">_{handle}_</span>
        )}
        {current && !showLogin && !inline && (
          <a
            className="jqzz-modal-page"
            href={view === "settings" ? "#/me/settings" : "#/me/you"}
            onClick={onClose}
            title="the same, as a page"
          >
            open as a page
            <svg viewBox="0 0 16 16" width="12" height="12" aria-hidden="true">
              <path
                d="M6 3h7v7M13 3 4 12"
                fill="none"
                stroke="currentColor"
                strokeWidth="1.6"
                strokeLinecap="round"
              />
            </svg>
          </a>
        )}
      </div>

      <div className="jqzz-modal-body" ref={body}>
        {view === "settings" ? (
          <div className="jqzz-modal-pane from-right" key="settings">
            <SettingsPanel />
            <div className="jqzz-modal-row">
              <button className="jqzz-modal-btn" onClick={() => turn("you")}>
                Back
              </button>
            </div>
          </div>
        ) : (
          <div
            className={`jqzz-modal-pane ${turned.current ? "from-left" : "still"}`}
            key="you"
          >
            {showLogin ? (
              <>
                <label className="jqzz-field-label" htmlFor="jqzz-login-id">
                  login key
                </label>
                <div className="jqzz-modal-inline">
                  <input
                    id="jqzz-login-id"
                    className="jqzz-modal-input mono"
                    type={peek ? "text" : "password"}
                    autoComplete="off"
                    placeholder="the login key from your other browser"
                    value={loginId}
                    autoFocus
                    onChange={(e) => setLoginId(e.target.value)}
                    onKeyDown={(e) => e.key === "Enter" && handleLogin()}
                  />
                  <button
                    type="button"
                    className="jqzz-dice jqzz-secret-toggle"
                    onClick={() => setPeek((v) => !v)}
                    aria-pressed={peek}
                    aria-label={peek ? "Hide the id" : "Show the id"}
                    title={peek ? "hide it" : "show it"}
                  >
                    <Glyph name={peek ? "EYE_OFF" : "EYE"} size={15} />
                  </button>
                </div>
                {googleOn && (
                  <div className="jqzz-google">
                    <span className="jqzz-google-or">or</span>
                    <GoogleButton
                      label="log in with Google"
                      disabled={loading}
                      onCredential={withGoogle}
                    />
                  </div>
                )}
              </>
            ) : (
              <>
                <label className="jqzz-field-label" htmlFor="jqzz-name">
                  name
                </label>
                <div className="jqzz-modal-inline">
                  <input
                    id="jqzz-name"
                    className="jqzz-modal-input"
                    maxLength={40}
                    placeholder="e.g. lonezsi"
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                  />
                  <button
                    type="button"
                    className="jqzz-dice"
                    onClick={() => setName(guestName())}
                    title="random name"
                    aria-label="Random name"
                  >
                    <span aria-hidden="true">⚄</span>
                  </button>
                </div>
                {current && (
                  <>
                    <label className="jqzz-field-label" htmlFor="jqzz-handle">
                      handle <span className="jqzz-optional">your @, made for you</span>
                    </label>
                    <input
                      id="jqzz-handle"
                      className="jqzz-modal-input"
                      placeholder="letters and numbers only"
                      value={handle}
                      onChange={(e) =>
                        setHandle(
                          e.target.value
                            .toLowerCase()
                            .replace(/[^a-z0-9]/g, ""),
                        )
                      }
                    />
                    <label className="jqzz-field-label" htmlFor="jqzz-email">
                      email <span className="jqzz-optional">optional</span>
                    </label>
                    <input
                      id="jqzz-email"
                      className="jqzz-modal-input"
                      placeholder="email@example.com"
                      type="email"
                      value={email}
                      onChange={(e) => setEmail(e.target.value)}
                    />
                    <div className="jqzz-field-label">picture</div>
                    <div className="jqzz-modal-picture">
                      <Avatar
                        user={{ id: current.id, name, profilePictureUrl }}
                        viewerId={current.id}
                        className="jqzz-identity-preview"
                      />
                      <ImagePicker
                        value={
                          profilePictureUrl.startsWith("gen:")
                            ? ""
                            : profilePictureUrl
                        }
                        onChange={setProfilePictureUrl}
                      />
                      <button
                        type="button"
                        className="jqzz-dice"
                        onClick={() => setProfilePictureUrl(avatarSeed())}
                        title="random picture"
                        aria-label="Random picture"
                      >
                        <span aria-hidden="true">⚄</span>
                      </button>
                      {profilePictureUrl && (
                        <button
                          type="button"
                          className="jqzz-modal-btn ghost"
                          onClick={() => setProfilePictureUrl("")}
                        >
                          Remove
                        </button>
                      )}
                    </div>
                    <div className="jqzz-field-label">
                      login key{" "}
                      <span className="jqzz-optional">
                        how you get this account on another device. keep it to yourself
                      </span>
                    </div>
                    <SecretId id={current.loginKey ?? ""} />
                    <a className="jqzz-optional jqzz-privacy-link" href="/foyer/privacy" target="_blank" rel="noopener">
                      what's kept about you, and how to get it deleted. for people 16 and over
                    </a>
                    {current.admin && (
                      <a className="jqzz-modal-btn ghost jqzz-admin-link" href="#/admin" onClick={onClose}>
                        <Glyph name="SETTINGS" size={13} /> admin panel
                      </a>
                    )}
                    <div className="jqzz-field-label">foyer</div>
                    <FoyerAccount />
                    {googleOn && (
                      <>
                        <div className="jqzz-field-label">google</div>
                        <GoogleAccount />
                      </>
                    )}
                  </>
                )}
              </>
            )}

            {error && (
              <p className="jqzz-modal-error" role="alert">
                {error}
              </p>
            )}

            <div className="jqzz-modal-row">
              {showLogin ? (
                <>
                  <button
                    className="jqzz-modal-btn"
                    onClick={() => setShowLogin(false)}
                  >
                    Back
                  </button>
                  <button
                    className="jqzz-modal-btn primary"
                    onClick={handleLogin}
                    disabled={loading || !loginId.trim()}
                  >
                    {loading ? "logging in..." : "Log in"}
                  </button>
                </>
              ) : !current ? (
                <>
                  <button
                    className="jqzz-modal-btn"
                    onClick={() => setShowLogin(true)}
                  >
                    Log in instead
                  </button>
                  <button
                    className="jqzz-modal-btn primary"
                    onClick={handleSave}
                    disabled={loading || !name.trim()}
                  >
                    {loading ? "making it..." : "Create"}
                  </button>
                </>
              ) : (
                <>
                  <button
                    className="jqzz-modal-btn"
                    onClick={onClose}
                    disabled={loading}
                  >
                    Cancel
                  </button>
                  <button
                    className="jqzz-modal-btn primary"
                    onClick={handleSave}
                    disabled={loading}
                  >
                    {loading ? "saving..." : "Save"}
                  </button>
                </>
              )}
            </div>

            {current && !showLogin && (
              <div className="jqzz-modal-row secondary">
                <button
                  className="jqzz-modal-btn ghost jqzz-slide-btn"
                  data-touch-tip
                  aria-label="Settings"
                  title="settings"
                  onClick={() => turn("settings")}
                  disabled={loading}
                >
                  <Glyph name="SETTINGS" size={15} />
                  <span className="jqzz-slide-btn-label">Settings</span>
                </button>
                <button
                  className="jqzz-modal-btn ghost jqzz-slide-btn"
                  data-touch-tip
                  aria-label="Log out"
                  title="log out"
                  onClick={handleLogout}
                  disabled={loading}
                >
                  <Glyph name="LOGOUT" size={15} />
                  <span className="jqzz-slide-btn-label">Log out</span>
                </button>
                <button
                  className="jqzz-modal-btn ghost jqzz-slide-btn"
                  data-touch-tip
                  aria-label="Switch user"
                  title="switch user"
                  onClick={() => {
                    setError(null);
                    setShowLogin(true);
                  }}
                  disabled={loading}
                >
                  <Glyph name="SWITCH" size={15} />
                  <span className="jqzz-slide-btn-label">Switch user</span>
                </button>
                <button
                  className={`jqzz-modal-btn ghost danger jqzz-slide-btn${del.armed ? " armed" : ""}`}
                  data-touch-tip
                  aria-label={del.armed ? "Confirm deleting your account" : "Delete account"}
                  title={del.armed ? "press again to delete your account and everything in it" : "delete account"}
                  onBlur={del.disarm}
                  onClick={handleDeleteAccount}
                  disabled={loading}
                >
                  <Glyph name="TRASH" size={15} />
                  <span className="jqzz-slide-btn-label">{del.armed ? "press again to delete" : "Delete account"}</span>
                </button>
                {del.armed && (
                  <p className="jqzz-annot" role="status">
                    your quizzes, pictures, stash, friends and drawings go with it, and it can't be undone. games you played stay in the other players' history.
                  </p>
                )}
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );

  if (inline) return card;
  return (
    <div className="jqzz-modal-overlay" data-state={state} onClick={onClose}>
      <div className="jqzz-overlay-bloom" aria-hidden="true" />
      {name && (
        <div className="jqzz-identity-modal-name OEF" aria-hidden="true">
          {name}
        </div>
      )}
      {card}
    </div>
  );
};
