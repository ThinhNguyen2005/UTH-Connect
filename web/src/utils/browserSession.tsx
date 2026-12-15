"use client";

import { createContext, useContext } from "react";

export const BrowserSessionContext = createContext<string | null | undefined>(undefined);

export function useBrowserSessionUserId() {
  return useContext(BrowserSessionContext);
}
