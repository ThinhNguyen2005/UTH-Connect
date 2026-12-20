"use client";

import { useParams } from "next/navigation";
import { useGetIdentity } from "@refinedev/core";
import { PortalLayout } from "@/components/layout/PortalLayout";
import { LostFoundForm } from "@/components/lost-found/LostFoundForm";
import { fetchLostFoundItem } from "@/features/lost-found/queries";
import type { AppUserIdentity } from "@/providers/auth-provider";
import { supabaseBrowserClient } from "@/utils/supabase-client";
import type { LostFoundItem } from "@/types/lostFound";
import { useEffect, useState } from "react";

export default function EditLostFoundPage() {
  const params = useParams<{ id: string }>();
  const { data: user, isLoading: identityLoading } = useGetIdentity<AppUserIdentity>();
  const [item, setItem] = useState<LostFoundItem | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(false);
  useEffect(() => {
    if (!user?.id) return;
    let active = true;
    void fetchLostFoundItem(supabaseBrowserClient, params.id).then((result) => {
      if (active) { setItem(result); setError(!result || result.user_id !== user.id); }
    }).catch(() => { if (active) setError(true); }).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [params.id, user?.id]);
  if (identityLoading || loading) return <PortalLayout><p role="status" className="py-12 text-center">Đang tải tin…</p></PortalLayout>;
  const permittedRole = user?.role === "admin" || user?.role === "organizer" || (user?.role === "student" && user.studentIdVerified);
  if (!permittedRole || !item || error || (user?.role !== "admin" && item.user_id !== user?.id)) return <PortalLayout><div className="mx-auto max-w-xl rounded-xl bg-white p-6 text-center ring-1 ring-slate-200"><h1 className="font-semibold">Không thể sửa tin này</h1><p className="mt-2 text-sm text-slate-600">Chỉ người đăng hoặc quản trị viên mới có thể sửa tin.</p></div></PortalLayout>;
  return <LostFoundForm key={item.id} userId={user.id} initialItem={item} admin={user.role === "admin"}/>;
}
