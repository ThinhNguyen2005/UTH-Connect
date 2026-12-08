"use client";

import { useEffect } from "react";

export default function RecoveryRedirect() {
  useEffect(() => {
    const { search, hash } = window.location;
    if (new URLSearchParams(search).get("code")) {
      window.location.href = `/auth/callback${search}`;
      return;
    }
    const params = new URLSearchParams(hash.substring(1));
    if (params.get("type") === "recovery" || params.get("error_code") || params.get("error")) {
      window.location.href = `/reset-password${hash}`;
    }
  }, []);
  return null;
}
