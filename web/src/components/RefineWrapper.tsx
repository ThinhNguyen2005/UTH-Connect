"use client";

import React, { useCallback, useEffect, useState } from "react";
import { usePathname, useRouter } from "next/navigation";
import { Refine, type GoConfig, type RouterProvider } from "@refinedev/core";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { dataProvider } from "@/providers/data-provider";
import { authProvider } from "@/providers/auth-provider";
import { accessControlProvider } from "@/providers/access-control-provider";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import { BrowserSessionContext } from "@/utils/browserSession";
import { createRefineSessionSync } from "@/utils/refineSessionSync";
import {
  attachCrossTabSessionSync,
  subscribeSessionInvalidation,
} from "@/utils/sessionCacheCoordinator";

function buildGoUrl(config: GoConfig): string {
  const base = config.to ?? "";
  if (!base) return "";
  const params = new URLSearchParams();
  if (config.query) {
    for (const [key, value] of Object.entries(config.query)) {
      if (value === null || value === undefined) continue;
      params.set(key, String(value));
    }
  }
  const queryString = params.toString();
  const hash = config.hash ? (config.hash.startsWith("#") ? config.hash : `#${config.hash}`) : "";
  if (!queryString) return `${base}${hash}`;
  return `${base}${base.includes("?") ? "&" : "?"}${queryString}${hash}`;
}

function useRefineGo() {
  const router = useRouter();
  return useCallback(
    (config: GoConfig) => {
      const url = buildGoUrl(config);
      if (config.type === "path") return url;
      if (!url) return;
      if (
        url === "/login" ||
        url.startsWith("/login?") ||
        url.startsWith("/login#")
      ) {
        // Full replace clears client query state, syncs middleware cookies, and avoids AdminGuard flash.
        if (typeof window !== "undefined") {
          window.location.replace(url);
        }
        return;
      }
      if (config.type === "replace") {
        router.replace(url);
      } else {
        router.push(url);
      }
    },
    [router]
  );
}

function useRefineBack() {
  const router = useRouter();
  return useCallback(() => {
    router.back();
  }, [router]);
}

function useRefineParse() {
  const pathname = usePathname();
  return useCallback(
    () => ({
      pathname: pathname ?? "/",
    }),
    [pathname]
  );
}

const routerProvider: RouterProvider = {
  go: useRefineGo,
  back: useRefineBack,
  parse: useRefineParse,
};

export const RefineWrapper: React.FC<{ children: React.ReactNode }> = ({
  children,
}) => {
  const router = useRouter();
  const [browserUserId, setBrowserUserId] = useState<string | null | undefined>(undefined);
  const [queryClient] = useState(
    () =>
      new QueryClient({
        defaultOptions: {
          queries: {
            refetchOnWindowFocus: false,
            retry: 1,
            staleTime: 30 * 1000,
          },
        },
      })
  );

  useEffect(() => {
    const clearQueryCaches = () => {
      void queryClient.cancelQueries();
      queryClient.clear();
      queryClient.getMutationCache().clear();
    };
    const sync = createRefineSessionSync(queryClient, () => router.refresh(), setBrowserUserId);
    const unsubscribeInvalidation = subscribeSessionInvalidation(({ reason }) => {
      clearQueryCaches();
      if (reason === "permission-revoked" || reason === "session-expired") {
        router.refresh();
      }
    });
    const detachCrossTab = attachCrossTabSessionSync((_reason, meta) => {
      clearQueryCaches();
      if (!meta.hasUser) {
        setBrowserUserId(null);
        router.refresh();
        return;
      }
      void supabaseBrowserClient.auth.getUser().then(({ data }) => {
        const uid = data.user && !data.user.is_anonymous ? data.user.id : null;
        setBrowserUserId(uid);
        router.refresh();
      });
    });
    const { data: { subscription } } = supabaseBrowserClient.auth.onAuthStateChange(
      (_event, session) => sync.change(session?.user && !session.user.is_anonymous ? session.user.id : null),
    );
    return () => {
      sync.dispose();
      unsubscribeInvalidation();
      detachCrossTab();
      subscription.unsubscribe();
    };
  }, [queryClient, router]);

  return (
    <BrowserSessionContext.Provider value={browserUserId}>
    <QueryClientProvider client={queryClient}>
      <Refine
        routerProvider={routerProvider}
        dataProvider={dataProvider}
        authProvider={authProvider}
        accessControlProvider={accessControlProvider}
        resources={[
          {
            name: "notifications",
            list: "/notifications",
            create: "/notifications/create",
            show: "/notifications/:id",
            meta: { label: "Thông báo" },
          },
          {
            name: "events",
            list: "/events",
            create: "/events/create",
            show: "/events/:id",
            meta: { label: "Sự kiện" },
          },
          {
            name: "housing_posts",
            list: "/housing",
            create: "/housing/create",
            show: "/housing/:id",
            meta: { label: "Ghép trọ & KTX" },
          },
          {
            name: "book_listings",
            list: "/books",
            create: "/books/create",
            show: "/books/:id",
            meta: { label: "Chợ sách giáo trình" },
          },
          {
            name: "lost_found_items",
            list: "/lost-found",
            create: "/lost-found/create",
            show: "/lost-found/:id",
            meta: { label: "Đồ thất lạc" },
          },
          {
            name: "profiles",
            list: "/admin/users",
            meta: { label: "Thành viên" },
          },
        ]}
        options={{
          disableTelemetry: true,
          reactQuery: { clientConfig: queryClient },
        }}
      >
        {children}
      </Refine>
    </QueryClientProvider>
    </BrowserSessionContext.Provider>
  );
};
