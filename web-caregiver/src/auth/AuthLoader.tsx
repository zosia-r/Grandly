import { LoaderCircle } from "lucide-react";

export const AuthLoader = () => (
  <div role="status" className="flex min-h-screen items-center justify-center bg-[#F5F5F9]">
    <LoaderCircle size={32} className="animate-spin text-[#6B4D8C]" />
    <span className="sr-only">Ładowanie...</span>
  </div>
);
