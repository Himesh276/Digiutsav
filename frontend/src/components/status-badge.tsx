import { statusTone } from "@/lib/format";

export function StatusBadge({ status }: { status: string }) {
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold tracking-wide ${statusTone(
        status
      )}`}
    >
      {status.replaceAll("_", " ")}
    </span>
  );
}
