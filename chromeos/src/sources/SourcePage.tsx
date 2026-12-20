import { Manager } from "./Manager";
import { useManagerRoute } from "./platform";
export function SourcePage() {
  return <Manager {...useManagerRoute()} />;
}
