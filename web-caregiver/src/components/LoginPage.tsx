import React, { useState } from "react";
import { LogIn } from "lucide-react";
import { loginWithGoogle } from "../firebase";
import type { LoginResult } from "../firebase";
import logoAlt from "../assets/logo_alt.png";

interface LoginPageProps {
  onLoginSuccess?: (data: LoginResult) => void;
}

export const LoginPage: React.FC<LoginPageProps> = ({ onLoginSuccess }) => {
  const [loading, setLoading] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);

  const handleGoogleLogin = async (): Promise<void> => {
    setLoading(true);
    setError(null);

    try {
      const authData = await loginWithGoogle();

      if (onLoginSuccess) {
        onLoginSuccess(authData);
      }
    } catch (err) {
      console.error("Błąd podczas logowania przez Google SSO:", err);
      setError("Nie udało się zalogować przez Google. Spróbuj ponownie.");
    } finally {
      setLoading(false);
    }
  };

  return (
    <div style={styles.container}>
      <div style={styles.card}>
        <div style={styles.brandMark}>
          <img src={logoAlt} alt="Logo OpiekaCare" style={styles.logo} />
          <span style={styles.brandName}>OpiekaCare</span>
        </div>

        <div style={styles.header}>
          <p style={styles.eyebrow}>PANEL OPIEKUNA</p>
          <h1 style={styles.title}>Dzień dobry, opiekunie!</h1>
          <p style={styles.subtitle}>Zaloguj się, aby przejść do panelu opieki.</p>
        </div>

        {error && (
          <div role="alert" style={styles.errorMessage}>
            {error}
          </div>
        )}

        <button
          onClick={handleGoogleLogin}
          disabled={loading}
          style={{
            ...styles.googleButton,
            opacity: loading ? 0.7 : 1,
            cursor: loading ? "not-allowed" : "pointer",
          }}
        >
          <LogIn size={18} />
          {loading ? "Logowanie..." : "Zaloguj się przez Google"}
        </button>

      </div>
    </div>
  );
};

const styles: Record<string, React.CSSProperties> = {
  container: {
    minHeight: "100vh",
    display: "flex",
    alignItems: "center",
    justifyContent: "center",
    padding: "24px",
    background: "linear-gradient(135deg, #F5F5F9 0%, #EEEAF5 100%)",
  },
  card: {
    maxWidth: "440px",
    width: "100%",
    backgroundColor: "#FFFFFF",
    borderRadius: "24px",
    padding: "40px",
    border: "1px solid #E3DEF0",
    boxShadow: "0 24px 60px rgba(58, 26, 92, 0.12)",
  },
  brandMark: {
    display: "flex",
    alignItems: "center",
    justifyContent: "center",
    gap: "12px",
    marginBottom: "36px",
  },
  logo: {
    width: "64px",
    height: "64px",
    objectFit: "cover",
    borderRadius: "16px",
  },
  brandName: {
    color: "#3A1A5C",
    fontSize: "22px",
    fontWeight: "700",
  },
  header: { textAlign: "center", marginBottom: "28px" },
  eyebrow: {
    margin: "0 0 8px",
    color: "#8873AD",
    fontSize: "11px",
    fontWeight: "700",
    letterSpacing: "1.5px",
  },
  title: { margin: "0", fontSize: "30px", fontWeight: "700", color: "#3A1A5C" },
  subtitle: { margin: "10px 0 0", fontSize: "14px", color: "#64748B" },
  errorMessage: {
    backgroundColor: "#FEF2F2",
    color: "#DC2626",
    padding: "10px",
    borderRadius: "10px",
    marginBottom: "16px",
    fontSize: "14px",
  },
  googleButton: {
    width: "100%",
    display: "flex",
    alignItems: "center",
    justifyContent: "center",
    gap: "10px",
    padding: "14px 16px",
    borderRadius: "12px",
    border: "0",
    backgroundColor: "#6B4D8C",
    color: "#FFFFFF",
    fontWeight: "600",
    fontSize: "14px",
    boxShadow: "0 8px 18px rgba(107, 77, 140, 0.22)",
  },
  footer: {
    margin: "22px 0 0",
    textAlign: "center",
    color: "#94A3B8",
    fontSize: "12px",
  },
};