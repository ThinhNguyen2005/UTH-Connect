export function downloadReportCsv({
  filename,
  csv,
}: {
  filename: string;
  csv: string;
}): void {
  const payload = csv.startsWith("\uFEFF") ? csv : "\uFEFF" + csv;
  const blob = new Blob([payload], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  try {
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
  } finally {
    a.remove();
    URL.revokeObjectURL(url);
  }
}
