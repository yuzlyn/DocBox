import { ArrowMaximize16Regular } from "@fluentui/react-icons";
import { ManagementPage, useSubpage } from "./Management";
import { useStrings } from "./i18n";
import { Button } from "./ui";

// 沿用手機端收款碼原圖，不裁切、不重新編碼。
const codes = {
  wechat: { src: "./support/wechat.png", width: 1118, height: 1524 },
  alipay: { src: "./support/alipay.jpg", width: 1080, height: 1620 },
};

export function Support({ close }: { close: () => void }) {
  const ui = useStrings();
  const { route, open, back } = useSubpage<keyof typeof codes>();
  if (route)
    return (
      <ManagementPage title={ui[route]} mode={route} close={back}>
        <Button
          className="flat supportZoom"
          aria-label={ui.back}
          onClick={back}
        >
          <img {...codes[route]} alt={ui[route]} draggable={false} />
        </Button>
      </ManagementPage>
    );
  return (
    <ManagementPage title={ui.support} mode="support" close={close}>
      <div className="supportCodes">
        {(["wechat", "alipay"] as const).map((id) => (
          <Button
            key={id}
            data-route={id}
            className="flat supportCode"
            onClick={() => open(id)}
          >
            <img {...codes[id]} alt="" draggable={false} />
            <span className="row">
              {ui[id]}
              <ArrowMaximize16Regular aria-hidden />
            </span>
          </Button>
        ))}
      </div>
    </ManagementPage>
  );
}
