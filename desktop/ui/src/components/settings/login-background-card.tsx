import { useLoginBackground } from "../../hooks/use-api";
import { BackgroundCard } from "./background-card";

export function LoginBackgroundCard() {
  return <BackgroundCard scope="login" query={useLoginBackground()} />;
}
