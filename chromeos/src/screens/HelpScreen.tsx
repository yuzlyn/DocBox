/**
 * 說明頁（`/help`）。
 *
 * 六段可折疊的說明。為什麼用 `<details>` 而不是自己管 `open` 狀態：
 * 瀏覽器原生就處理了鍵盤操作、`Ctrl+F` 展開、螢幕閱讀器的展開語意，
 * 自己寫一份只會少掉這些，還要多維護一份 state。
 *
 * 標題與內文能從字串表拿的就拿（`s.previewMath`、`s.writingGuide`、
 * `s.fontImport`、`s.guideHint`…），拿不到的才寫成本地對照表 ——
 * 這樣字串表補上對應鍵之後，只要把 `LOCAL` 換成 `s.xxx` 就好。
 */

import {useState, type ReactNode} from 'react';

import type {AppStrings, Lang} from '../i18n/strings';
import {goBack} from '../shell';
import {Constrained, TopAppBar} from '../ui/components';
import {ContentMaxWidthSettings} from '../theme/tokens';
import {useApp} from '../state/app';
import './misc.css';

const PROJECT_REPO = 'https://github.com/yuzlyn/DocBox';
const PROJECT_ISSUES = 'https://github.com/yuzlyn/DocBox/issues';

/**
 * 字串表沒有的文案。
 *
 * 鍵名照 `help*` 的命名慣例取，之後補進 `AppStrings.kt` 就可以直接對應。
 */
const LOCAL: Record<
  Lang,
  {
    markdownTitle: string;
    markdownLead: string;
    mathBody: string;
    shortcutsTitle: string;
    shortcutsLead: string;
    saveLabel: string;
    repoTitle: string;
    repoBody: string;
    issuesLabel: string;
    syntaxColumn: string;
    resultColumn: string;
    shortcutColumn: string;
    actionColumn: string;
  }
> = {
  'zh-TW': {
    markdownTitle: 'Markdown 語法',
    markdownLead: '編輯區就是純文字，下面的符號打完預覽會自己排好。',
    mathBody:
      '用 $ 包住行內公式（$a^2 + b^2 = c^2$），用 $$ 包住獨立一行的公式。公式只在預覽裡排版，原始檔永遠是可讀的文字。',
    shortcutsTitle: '鍵盤快速鍵',
    shortcutsLead: '接上實體鍵盤時可用；手機上的外接鍵盤同樣有效。',
    saveLabel: '存檔',
    repoTitle: '專案倉庫',
    repoBody:
      '原始碼、版本紀錄與問題回報都在 GitHub。App 本身不連網，只有你按下這個連結時才會離開。',
    issuesLabel: '回報問題',
    syntaxColumn: '輸入',
    resultColumn: '結果',
    shortcutColumn: '按鍵',
    actionColumn: '動作',
  },
  'zh-CN': {
    markdownTitle: 'Markdown 语法',
    markdownLead: '编辑区就是纯文本，下面的符号打完预览会自己排好。',
    mathBody:
      '用 $ 包住行内公式（$a^2 + b^2 = c^2$），用 $$ 包住独立一行的公式。公式只在预览里排版，原始文件永远是纯文本。',
    shortcutsTitle: '键盘快捷键',
    shortcutsLead: '接上实体键盘时可用；手机上的外接键盘同样有效。',
    saveLabel: '保存',
    repoTitle: '项目仓库',
    repoBody:
      '源码、版本记录与问题反馈都在 GitHub。App 本身不联网，只有你按下这个链接时才会离开。',
    issuesLabel: '反馈问题',
    syntaxColumn: '输入',
    resultColumn: '结果',
    shortcutColumn: '按键',
    actionColumn: '动作',
  },
  'en-US': {
    markdownTitle: 'Markdown syntax',
    markdownLead:
      'The editor is plain text. Type these marks and the preview lays them out.',
    mathBody:
      'Wrap inline math in $ signs ($a^2 + b^2 = c^2$) and a standalone formula in $$. Math is only typeset in the preview — the source file stays readable text.',
    shortcutsTitle: 'Keyboard shortcuts',
    shortcutsLead:
      'Available with a hardware keyboard, including one paired with a phone.',
    saveLabel: 'Save',
    repoTitle: 'Repository',
    repoBody:
      'Source, release history and issue tracking live on GitHub. The app itself never goes online; it only leaves when you press one of these links.',
    issuesLabel: 'Report an issue',
    syntaxColumn: 'Type',
    resultColumn: 'Result',
    shortcutColumn: 'Keys',
    actionColumn: 'Action',
  },
  'fr-FR': {
    markdownTitle: 'Syntaxe Markdown',
    markdownLead:
      "L'éditeur est du texte brut. Tapez ces marques et l'aperçu les met en forme.",
    mathBody:
      "Entourez les formules en ligne de $ ($a^2 + b^2 = c^2$) et une formule seule de $$. Les maths ne sont composées que dans l'aperçu — le fichier source reste du texte lisible.",
    shortcutsTitle: 'Raccourcis clavier',
    shortcutsLead:
      'Disponibles avec un clavier physique, y compris un clavier appairé à un téléphone.',
    saveLabel: 'Enregistrer',
    repoTitle: 'Dépôt du projet',
    repoBody:
      "Le code source, l'historique des versions et le suivi des problèmes sont sur GitHub. L'application elle-même ne va jamais en ligne ; elle ne quitte la page que si vous appuyez sur un de ces liens.",
    issuesLabel: 'Signaler un problème',
    shortcutColumn: 'Touches',
    actionColumn: 'Action',
    syntaxColumn: 'Saisie',
    resultColumn: 'Résultat',
  },
};

/** 對照表裡的佔位字。放這裡而不是字串表：它不是介面文案，是語法示範的一部分。 */
const MARKDOWN_PLACEHOLDER: Record<string, string> = {
  'zh-TW': '文字',
  'zh-CN': '文字',
  'en-US': 'text',
  'fr-FR': 'texte',
};

/**
 * Markdown 對照表的列。左邊是符號，右邊直接取字串表裡既有的格式名稱。
 *
 * 符號本身是語言中立的（`**` 就是 `**`），但夾在中間的佔位字不是——
 * 英文介面寫「**文字**」看起來像漏翻，所以佔位字跟介面語言走。
 */
function markdownRows(
  s: AppStrings,
  placeholder: string,
): Array<[string, string]> {
  const WS = placeholder;
  return [
    ['# ', s.editorFormatH1],
    ['## ', s.editorFormatH2],
    ['### ', s.editorFormatH3],
    // 佔位字跟著介面語言走：英文介面裡出現「文字」會很像漏翻。
    [`**${WS}**`, s.editorFormatBold],
    [`*${WS}*`, s.editorFormatItalic],
    [`~~${WS}~~`, s.editorFormatStrike],
    [`==${WS}==`, s.editorFormatHighlight],
    [`\`${WS}\``, s.editorFormatInlineCode],
    ['> ', s.editorFormatQuote],
    ['- ', s.editorFormatBullet],
    ['1. ', s.editorFormatOrdered],
    ['- [ ] ', s.editorFormatTask],
    [`$${WS}$`, s.editorFormatMath],
    [`$$${WS}$$`, s.editorFormatMathBlock],
  ];
}

/** 快速鍵。動作名稱一律用字串表既有的鍵，不另外寫。 */
function shortcutRows(
  s: AppStrings,
  local: (typeof LOCAL)[Lang],
): Array<[string, string]> {
  return [
    ['Ctrl / ⌘ + Z', s.editorUndo],
    ['Ctrl / ⌘ + Shift + Z', s.editorRedo],
    ['Ctrl / ⌘ + S', local.saveLabel],
    ['Ctrl / ⌘ + F', s.find],
    ['Ctrl / ⌘ + A', s.selectAll],
    ['Ctrl / ⌘ + B', s.editorFormatBold],
    ['Ctrl / ⌘ + I', s.editorFormatItalic],
    ['Esc', s.cancel],
  ];
}

export function HelpScreen() {
  const {strings: s, lang} = useApp();
  const local = LOCAL[lang];

  return (
    <div className="misc-page">
      <TopAppBar title={s.help} onBack={goBack} backLabel={s.back} />

      <div className="misc-scroll">
        <Constrained maxWidth={ContentMaxWidthSettings} className="help-column">
          {/* 1 ── Markdown */}
          <Section title={local.markdownTitle} defaultOpen>
            <p className="t-body-medium help-lead">{local.markdownLead}</p>
            <table className="help-table t-body-small">
              <thead>
                <tr>
                  <th>{local.syntaxColumn}</th>
                  <th>{local.resultColumn}</th>
                </tr>
              </thead>
              <tbody>
                {markdownRows(s, MARKDOWN_PLACEHOLDER[lang]).map(
                  ([syntax, result]) => (
                    <tr key={syntax}>
                      <td>
                        <code className="help-code">{syntax}</code>
                      </td>
                      <td>{result}</td>
                    </tr>
                  ),
                )}
              </tbody>
            </table>
          </Section>

          {/* 2 ── 數學 */}
          <Section title={s.previewMath}>
            <p className="t-body-medium help-lead">{local.mathBody}</p>
          </Section>

          {/* 3 ── 書寫輔助線 */}
          <Section title={s.writingGuide}>
            <p className="t-body-medium help-lead">{s.guideHint}</p>
            <ul className="help-list t-body-medium">
              <li>{s.guideNone}</li>
              <li>{s.guideRuled}</li>
              <li>{s.guideGrid}</li>
            </ul>
          </Section>

          {/* 4 ── 匯入字型 */}
          <Section title={s.fontImport}>
            <p className="t-body-medium help-lead">{s.fontImportHint}</p>
            <p className="t-body-medium help-lead">{s.fontEmpty}</p>
          </Section>

          {/* 5 ── 快速鍵 */}
          <Section title={local.shortcutsTitle}>
            <p className="t-body-medium help-lead">{local.shortcutsLead}</p>
            <table className="help-table t-body-small">
              <thead>
                <tr>
                  <th>{local.shortcutColumn}</th>
                  <th>{local.actionColumn}</th>
                </tr>
              </thead>
              <tbody>
                {shortcutRows(s, local).map(([keys, action]) => (
                  <tr key={keys}>
                    <td>
                      <kbd className="help-kbd">{keys}</kbd>
                    </td>
                    <td>{action}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Section>

          {/* 6 ── 倉庫 */}
          <Section title={local.repoTitle}>
            <p className="t-body-medium help-lead">{local.repoBody}</p>
            <div className="help-links">
              <a
                className="help-link t-label-large"
                href={PROJECT_REPO}
                target="_blank"
                rel="noreferrer"
              >
                github.com/yuzlyn/DocBox
              </a>
              <a
                className="help-link t-label-large"
                href={PROJECT_ISSUES}
                target="_blank"
                rel="noreferrer"
              >
                {local.issuesLabel}
              </a>
            </div>
          </Section>
        </Constrained>
      </div>
    </div>
  );
}

// ---------------------------------------------------------------- 折疊段

/**
 * 一段說明。
 *
 * 用 `<details>` + `<summary>`：原生折疊、原生鍵盤支援、原生 `Ctrl+F` 展開。
 * 補一個自己畫的箭頭是因為 Safari 的預設標記在不同版本長得不一樣。
 */
function Section({
  title,
  defaultOpen = false,
  children,
}: {
  title: string;
  defaultOpen?: boolean;
  children: ReactNode;
}) {
  // 箭頭旋轉需要知道展開狀態，所以還是要接 `onToggle`。
  const [open, setOpen] = useState(defaultOpen);
  return (
    <details
      className="help-section"
      open={open}
      onToggle={event => setOpen(event.currentTarget.open)}
    >
      <summary className="help-summary">
        <span className="t-title-medium help-summary-title">{title}</span>
        <span className="mi help-chevron" data-open={open} aria-hidden="true">
          expand_more
        </span>
      </summary>
      <div className="help-body">{children}</div>
    </details>
  );
}
