import { useState, type FormEvent } from "react";
import {
  createUserWithEmailAndPassword,
  sendPasswordResetEmail,
  signInWithEmailAndPassword,
  signInWithPopup,
  updateProfile,
} from "firebase/auth";
import {
  AlertTriangle,
  Cloud,
  KeyRound,
  Lock,
  Mail,
  Router,
  ShieldCheck,
  UserPlus,
} from "lucide-react";
import {
  auth,
  getMissingFirebaseEnvKeys,
  googleProvider,
  isFirebaseConfigured,
} from "../lib/firebase";

type AuthMode = "signin" | "signup" | "reset";

export function AuthGate() {
  const [mode, setMode] = useState<AuthMode>("signin");
  const [displayName, setDisplayName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  if (!isFirebaseConfigured || !auth) {
    const missing = getMissingFirebaseEnvKeys();
    return (
      <div className="min-h-screen bg-[#0B0F19] flex items-center justify-center p-6">
        <div className="w-full max-w-xl rounded-2xl bg-[#131927] border border-[#243047] p-8 shadow-2xl">
          <div className="flex items-center gap-3 mb-4">
            <div className="h-11 w-11 rounded-xl bg-[#00F0FF]/15 border border-[#00F0FF]/40 flex items-center justify-center">
              <KeyRound className="w-5 h-5 text-[#00F0FF]" />
            </div>
            <div>
              <h1 className="text-xl font-bold text-[#F1F5F9]">
                Configure Firebase Environment Variables
              </h1>
              <p className="text-xs text-[#94A3B8]">
                Zero secrets are stored in code. Add these variables in Vercel or local{" "}
                <code className="text-[#00F0FF]">.env.local</code>.
              </p>
            </div>
          </div>

          <div className="rounded-xl bg-[#0E1320] border border-[#243047] p-4 font-mono text-xs space-y-1.5 mb-5">
            {missing.map((key) => (
              <div key={key} className="flex items-center justify-between text-[#CBD5E1]">
                <span className="text-[#00F0FF]">{key}</span>
                <span className="text-[#F59E0B]">missing</span>
              </div>
            ))}
          </div>

          <p className="text-xs text-[#94A3B8] leading-relaxed">
            In Vercel, open <strong className="text-[#F1F5F9]">Project Settings → Environment Variables</strong>,
            paste the Firebase Web SDK values from your <code className="text-[#10B981]">vs-codium-laptop</code>{" "}
            Firebase Console, and redeploy.
          </p>
        </div>
      </div>
    );
  }

  async function handleEmailSubmit(e: FormEvent) {
    e.preventDefault();
    if (!auth) return;
    setError(null);
    setNotice(null);
    setLoading(true);
    try {
      const cleanEmail = email.trim();
      if (mode === "reset") {
        await sendPasswordResetEmail(auth, cleanEmail);
        setNotice("Password reset link sent. Check your inbox.");
        setMode("signin");
      } else if (mode === "signup") {
        const cred = await createUserWithEmailAndPassword(auth, cleanEmail, password);
        if (displayName.trim()) {
          await updateProfile(cred.user, { displayName: displayName.trim().slice(0, 100) });
        }
      } else {
        await signInWithEmailAndPassword(auth, cleanEmail, password);
      }
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Authentication failed.";
      if (msg.includes("auth/operation-not-allowed")) {
        setError(
          "Email/Password sign-in is not yet enabled in Firebase Console. Enable Authentication → Sign-in method → Email/Password for project vs-codium-laptop, or use Continue with Google below."
        );
      } else {
        setError(msg.replace("Firebase: ", ""));
      }
    } finally {
      setLoading(false);
    }
  }

  async function handleGoogleSignIn() {
    if (!auth || !googleProvider) return;
    setError(null);
    setNotice(null);
    setLoading(true);
    try {
      await signInWithPopup(auth, googleProvider);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Google Sign-In failed.";
      setError(msg.replace("Firebase: ", ""));
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="min-h-screen bg-[#0B0F19] relative overflow-hidden flex items-center justify-center p-4 sm:p-6">
      {/* Subtle cyber ambient glow */}
      <div className="pointer-events-none absolute -top-32 -left-32 h-96 w-96 rounded-full bg-[#00F0FF]/10 blur-3xl" />
      <div className="pointer-events-none absolute -bottom-32 -right-32 h-96 w-96 rounded-full bg-[#A855F7]/10 blur-3xl" />

      <div className="relative w-full max-w-5xl grid grid-cols-1 lg:grid-cols-12 gap-6 items-center">
        {/* Left brand panel */}
        <div className="lg:col-span-6 space-y-6 p-2 sm:p-4">
          <div className="inline-flex items-center gap-2 px-3 py-1.5 rounded-full bg-[#131927] border border-[#243047] text-xs font-semibold text-[#00F0FF]">
            <span className="h-2 w-2 rounded-full bg-[#10B981] animate-pulse" />
            ANDROID ↔ WEB CLOUD GATEWAY
          </div>

          <div className="space-y-3">
            <div className="flex items-center gap-3">
              <div className="h-12 w-12 rounded-2xl bg-[#00F0FF]/15 border border-[#00F0FF]/40 flex items-center justify-center">
                <Router className="w-6 h-6 text-[#00F0FF]" />
              </div>
              <h1 className="text-3xl sm:text-4xl font-extrabold tracking-tight text-[#F1F5F9]">
                OmniRoute <span className="text-[#00F0FF]">OS</span>
              </h1>
            </div>
            <p className="text-sm sm:text-base text-[#94A3B8] leading-relaxed max-w-lg">
              Operate your multi-provider AI gateway from desktop or mobile. Real-time token
              savings, 19 routing strategies, instant 429 failover, and live Firebase Firestore
              synchronization on the Zero-Budget Free Tier.
            </p>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <FeatureTile
              icon={<Cloud className="w-4 h-4 text-[#00F0FF]" />}
              title="Live Sync"
              desc="Instant Android & Web Firestore updates"
            />
            <FeatureTile
              icon={<ShieldCheck className="w-4 h-4 text-[#10B981]" />}
              title="Zero-Trust"
              desc="Per-user isolation & masked keys"
            />
            <FeatureTile
              icon={<Lock className="w-4 h-4 text-[#A855F7]" />}
              title="Free Tier"
              desc="Zero budget Firebase + Vercel deploy"
            />
          </div>
        </div>

        {/* Right Auth card */}
        <div className="lg:col-span-6">
          <div className="rounded-2xl bg-[#131927] border border-[#243047] p-6 sm:p-8 shadow-2xl">
            <div className="flex items-center justify-between mb-6">
              <div>
                <h2 className="text-xl font-bold text-[#F1F5F9]">
                  {mode === "signin"
                    ? "Sign in to Console"
                    : mode === "signup"
                      ? "Create Operator Account"
                      : "Reset Password"}
                </h2>
                <p className="text-xs text-[#94A3B8] mt-0.5">
                  Email &amp; Password or Google Sign-In
                </p>
              </div>
              <div className="flex rounded-lg bg-[#0E1320] p-1 border border-[#243047] text-xs">
                <button
                  type="button"
                  onClick={() => {
                    setMode("signin");
                    setError(null);
                  }}
                  className={`px-3 py-1.5 rounded-md font-semibold transition ${
                    mode === "signin"
                      ? "bg-[#1B2335] text-[#00F0FF]"
                      : "text-[#64748B] hover:text-[#CBD5E1]"
                  }`}
                >
                  Sign In
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setMode("signup");
                    setError(null);
                  }}
                  className={`px-3 py-1.5 rounded-md font-semibold transition ${
                    mode === "signup"
                      ? "bg-[#1B2335] text-[#00F0FF]"
                      : "text-[#64748B] hover:text-[#CBD5E1]"
                  }`}
                >
                  Sign Up
                </button>
              </div>
            </div>

            {error && (
              <div className="mb-4 rounded-xl bg-[#EF4444]/10 border border-[#EF4444]/40 p-3 flex items-start gap-2.5 text-xs text-[#FCA5A5]">
                <AlertTriangle className="w-4 h-4 text-[#EF4444] shrink-0 mt-0.5" />
                <span>{error}</span>
              </div>
            )}

            {notice && (
              <div className="mb-4 rounded-xl bg-[#10B981]/10 border border-[#10B981]/40 p-3 text-xs text-[#6EE7B7]">
                {notice}
              </div>
            )}

            <form onSubmit={handleEmailSubmit} className="space-y-4">
              {mode === "signup" && (
                <div>
                  <label className="block text-xs font-medium text-[#94A3B8] mb-1.5">
                    Display Name
                  </label>
                  <div className="relative">
                    <UserPlus className="w-4 h-4 text-[#64748B] absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input
                      type="text"
                      value={displayName}
                      onChange={(e) => setDisplayName(e.target.value)}
                      placeholder="Alex Operator"
                      maxLength={100}
                      className="w-full rounded-xl bg-[#0E1320] border border-[#243047] pl-10 pr-4 py-2.5 text-sm text-[#F1F5F9] placeholder-[#64748B] focus:outline-none focus:border-[#00F0FF]"
                    />
                  </div>
                </div>
              )}

              <div>
                <label className="block text-xs font-medium text-[#94A3B8] mb-1.5">
                  Email Address
                </label>
                <div className="relative">
                  <Mail className="w-4 h-4 text-[#64748B] absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type="email"
                    required
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="operator@domain.com"
                    className="w-full rounded-xl bg-[#0E1320] border border-[#243047] pl-10 pr-4 py-2.5 text-sm text-[#F1F5F9] placeholder-[#64748B] focus:outline-none focus:border-[#00F0FF]"
                  />
                </div>
              </div>

              {mode !== "reset" && (
                <div>
                  <div className="flex items-center justify-between mb-1.5">
                    <label className="text-xs font-medium text-[#94A3B8]">Password</label>
                    {mode === "signin" && (
                      <button
                        type="button"
                        onClick={() => {
                          setMode("reset");
                          setError(null);
                        }}
                        className="text-xs text-[#00F0FF] hover:underline"
                      >
                        Forgot password?
                      </button>
                    )}
                  </div>
                  <div className="relative">
                    <Lock className="w-4 h-4 text-[#64748B] absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input
                      type="password"
                      required
                      minLength={6}
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      placeholder="••••••••"
                      className="w-full rounded-xl bg-[#0E1320] border border-[#243047] pl-10 pr-4 py-2.5 text-sm text-[#F1F5F9] placeholder-[#64748B] focus:outline-none focus:border-[#00F0FF]"
                    />
                  </div>
                </div>
              )}

              <button
                type="submit"
                disabled={loading}
                className="w-full rounded-xl bg-[#00F0FF] hover:bg-[#33F3FF] disabled:opacity-50 text-[#0B0F19] font-bold py-2.5 text-sm transition cursor-pointer"
              >
                {loading
                  ? "Authenticating..."
                  : mode === "signin"
                    ? "Sign In with Email"
                    : mode === "signup"
                      ? "Create Account"
                      : "Send Reset Link"}
              </button>
            </form>

            <div className="relative my-5">
              <div className="absolute inset-0 flex items-center">
                <div className="w-full border-t border-[#243047]" />
              </div>
              <div className="relative flex justify-center text-xs">
                <span className="bg-[#131927] px-3 text-[#64748B]">
                  or sync directly with your Android Google account
                </span>
              </div>
            </div>

            <button
              type="button"
              disabled={loading}
              onClick={handleGoogleSignIn}
              className="w-full rounded-xl bg-[#1B2335] hover:bg-[#243047] border border-[#243047] text-[#F1F5F9] font-semibold py-2.5 text-sm transition flex items-center justify-center gap-2.5 cursor-pointer"
            >
              <svg className="w-4 h-4" viewBox="0 0 24 24" aria-hidden="true">
                <path
                  fill="#4285F4"
                  d="M23.745 12.27c0-.79-.07-1.54-.19-2.27h-11.3v4.51h6.47c-.29 1.48-1.14 2.73-2.4 3.58v3h3.86c2.26-2.09 3.56-5.17 3.56-8.82z"
                />
                <path
                  fill="#34A853"
                  d="M12.255 24c3.24 0 5.95-1.08 7.93-2.91l-3.86-3c-1.08.72-2.45 1.16-4.07 1.16-3.13 0-5.78-2.11-6.73-4.96h-3.98v3.09C3.515 21.3 7.565 24 12.255 24z"
                />
                <path
                  fill="#FBBC05"
                  d="M5.525 14.29c-.25-.72-.38-1.49-.38-2.29s.14-1.57.38-2.29V6.62h-3.98a11.86 11.86 0 000 10.76l3.98-3.09z"
                />
                <path
                  fill="#EA4335"
                  d="M12.255 4.75c1.77 0 3.35.61 4.6 1.8l3.42-3.42C18.205 1.19 15.495 0 12.255 0c-4.69 0-8.74 2.7-10.71 6.62l3.98 3.09c.95-2.85 3.6-4.96 6.73-4.96z"
                />
              </svg>
              Continue with Google
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}

function FeatureTile({
  icon,
  title,
  desc,
}: {
  icon: React.ReactNode;
  title: string;
  desc: string;
}) {
  return (
    <div className="rounded-xl bg-[#131927] border border-[#243047] p-3.5">
      <div className="flex items-center gap-2 mb-1">
        {icon}
        <span className="text-xs font-bold text-[#F1F5F9]">{title}</span>
      </div>
      <p className="text-[11px] text-[#94A3B8] leading-snug">{desc}</p>
    </div>
  );
}
