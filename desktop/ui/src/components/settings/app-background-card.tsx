import { useAppBackground } from "../../hooks/use-api";
import { BackgroundCard } from "./background-card";

export function AppBackgroundCard() {
  return <BackgroundCard scope="app" query={useAppBackground()} />;
}
