import type { Metadata } from "next";

export const metadata: Metadata = {
  title: {
    default: "Quản trị UTH",
    template: "%s | UTH Admin",
  },
};

export default function AdminRouteLayout({
  children,
}: Readonly<{ children: React.ReactNode }>) {
  return children;
}
