import { read, type Note } from "./api";
import type { Locale } from "./i18n";
export const sampleKey = "docbox-sample-v1";
const traditional = [
  [
    "旅行計畫",
    "京都・秋日漫遊",
    "沿著鴨川慢慢走，從清晨的嵐山到傍晚的祇園。\n\n## 第一天\n- 竹林小徑\n- 渡月橋\n- 錦市場",
    "kyoto",
  ],
  [
    "工作",
    "本週待辦事項",
    "- [x] 整理產品需求文件\n- [x] 完成首頁設計稿\n- [ ] 準備週五的設計評審\n- [ ] 更新專案進度",
  ],
  [
    "學習",
    "資料庫系統筆記",
    "關聯式資料庫透過資料表儲存資訊，使用主鍵與外鍵建立表格之間的關聯。\n\n## 正規化\n減少冗餘，避免更新異常。",
  ],
  [
    "閱讀摘錄",
    "《原子習慣》閱讀筆記",
    "> 每一天的微小改變，都在累積成未來的自己。\n\n讓好習慣變得顯而易見、充滿吸引力、輕而易舉、令人滿足。",
  ],
  [
    "生活",
    "海邊的午後",
    "海風吹過草坡，遠處有一艘白色的小帆船。\n\n下次來的時候，記得帶上速寫本。",
    "coast",
  ],
  [
    "工作",
    "文書匣子設計規範",
    "讓筆記與閱讀自然銜接，保持介面簡潔，將使用者的注意力留給內容。\n\n- 統一字級與間距\n- 支援深色主題",
  ],
  [
    "學習",
    "Markdown 快速入門",
    "使用 **粗體** 標示重點，使用 *斜體* 加上強調。\n\n- [ ] 試著加入一個待辦項目\n- [ ] 切換到預覽模式",
  ],
  ["生活", "週末採買清單", "- [x] 新鮮水果和蔬菜\n- [ ] 燕麥奶\n- [ ] 咖啡豆"],
  ["旅行計畫", "山間露營日誌", "雲霧漸漸散開，湖面映出群山的輪廓。", "lake"],
];

export function samples(): Note[] {
  return read(
    sampleKey,
    traditional.map(([notebookTag, title, content, cover], i) => {
      const lastModified =
        Date.now() - [5, 32, 120, 240, 1450, 1800, 3000, 4400, 7200][i] * 60000;
      return {
        id: "example-" + i,
        title,
        content,
        cover,
        notebookTag,
        lastModified,
        createdAt: lastModified,
      };
    }),
  );
}
const examples: Record<Locale, string[][]> = {
  "zh-TW": traditional,
  "zh-CN": [
    [
      "旅行计划",
      "京都・秋日漫游",
      "沿着鸭川慢慢走，从清晨的岚山到傍晚的祇园。\n\n## 第一天\n- 竹林小径\n- 渡月桥\n- 锦市场",
    ],
    [
      "工作",
      "本周待办事项",
      "- [x] 整理产品需求文档\n- [x] 完成首页设计稿\n- [ ] 准备周五的设计评审\n- [ ] 更新项目进度",
    ],
    [
      "学习",
      "数据库系统笔记",
      "关系型数据库通过数据表存储信息，使用主键和外键建立表之间的关联。\n\n## 规范化\n减少冗余，避免更新异常。",
    ],
    [
      "阅读摘录",
      "《原子习惯》阅读笔记",
      "> 每一天的微小改变，都在累积成未来的自己。\n\n让好习惯变得显而易见、充满吸引力、轻而易举、令人满足。",
    ],
    [
      "生活",
      "海边的午后",
      "海风吹过草坡，远处有一艘白色的小帆船。\n\n下次来的时候，记得带上速写本。",
    ],
    [
      "工作",
      "文书匣子设计规范",
      "让笔记与阅读自然衔接，保持界面简洁，将用户的注意力留给内容。\n\n- 统一字号与间距\n- 支持深色主题",
    ],
    [
      "学习",
      "Markdown 快速入门",
      "使用 **粗体** 标示重点，使用 *斜体* 加上强调。\n\n- [ ] 试着加入一个待办事项\n- [ ] 切换到预览模式",
    ],
    [
      "生活",
      "周末购物清单",
      "- [x] 新鲜水果和蔬菜\n- [ ] 燕麦奶\n- [ ] 咖啡豆",
    ],
    ["旅行计划", "山间露营日记", "云雾渐渐散开，湖面映出群山的轮廓。"],
  ],
  "en-US": [
    [
      "Travel",
      "Autumn in Kyoto",
      "Follow the Kamo River from Arashiyama at dawn to Gion in the evening.\n\n## Day one\n- Bamboo grove\n- Togetsukyo Bridge\n- Nishiki Market",
    ],
    [
      "Work",
      "This week’s tasks",
      "- [x] Review product requirements\n- [x] Finish the home screen design\n- [ ] Prepare for Friday’s design review\n- [ ] Update the project plan",
    ],
    [
      "Study",
      "Database systems",
      "Relational databases store information in tables. Primary and foreign keys link records across tables.\n\n## Normalization\nReduce redundancy and prevent update anomalies.",
    ],
    [
      "Reading",
      "Notes on Atomic Habits",
      "> Small changes each day shape who we become.\n\nMake good habits obvious, attractive, easy and satisfying.",
    ],
    [
      "Life",
      "An afternoon by the sea",
      "The wind swept over the hillside. A white sailboat drifted in the distance.\n\nBring a sketchbook next time.",
    ],
    [
      "Work",
      "DocBox design guidelines",
      "Make it easy to move between reading and writing. Keep the focus on the page.\n\n- Use consistent typography and spacing\n- Support dark mode",
    ],
    [
      "Study",
      "Getting started with Markdown",
      "Use **bold** for key points and *italics* for emphasis.\n\n- [ ] Add a task\n- [ ] Try preview mode",
    ],
    [
      "Life",
      "Weekend shopping list",
      "- [x] Fresh fruit and vegetables\n- [ ] Oat milk\n- [ ] Coffee beans",
    ],
    [
      "Travel",
      "Camping in the mountains",
      "As the mist cleared, the mountains appeared in the reflection on the lake.",
    ],
  ],
  "fr-FR": [
    [
      "Voyages",
      "Kyoto en automne",
      "Longer la rivière Kamo, d’Arashiyama au petit matin jusqu’à Gion le soir.\n\n## Premier jour\n- Bambouseraie\n- Pont Togetsukyo\n- Marché de Nishiki",
    ],
    [
      "Travail",
      "Tâches de la semaine",
      "- [x] Relire le cahier des charges\n- [x] Finir la maquette de l’accueil\n- [ ] Préparer la réunion de vendredi\n- [ ] Mettre à jour le planning",
    ],
    [
      "Études",
      "Bases de données",
      "Une base relationnelle stocke les informations dans des tables reliées par des clés primaires et étrangères.\n\n## Normalisation\nRéduire la redondance et éviter les anomalies de mise à jour.",
    ],
    [
      "Lectures",
      "Notes sur Un rien peut tout changer",
      "> Les petits changements du quotidien façonnent notre avenir.\n\nRendre les bonnes habitudes évidentes, attrayantes, faciles et satisfaisantes.",
    ],
    [
      "Quotidien",
      "Un après-midi à la mer",
      "La brise caresse la colline. Au loin, un petit voilier blanc.\n\nPenser à prendre mon carnet de croquis la prochaine fois.",
    ],
    [
      "Travail",
      "Guide de conception de BoîteDoc",
      "Faciliter le passage de la lecture à l’écriture et garder le contenu au premier plan.\n\n- Harmoniser la typographie et les espacements\n- Prévoir un thème sombre",
    ],
    [
      "Études",
      "Premiers pas avec Markdown",
      "Utilisez le **gras** pour les points clés et l’*italique* pour insister.\n\n- [ ] Ajouter une tâche\n- [ ] Essayer l’aperçu",
    ],
    [
      "Quotidien",
      "Courses du week-end",
      "- [x] Fruits et légumes frais\n- [ ] Lait d’avoine\n- [ ] Café en grains",
    ],
    [
      "Voyages",
      "Camping en montagne",
      "La brume se dissipe et les montagnes se reflètent dans le lac.",
    ],
  ],
};

// Only pristine examples are translated. Keep edited notes and user-created notebooks intact.
export function localizeSamples(notes: Note[], locale: Locale): Note[] {
  return notes.map((note) => {
    if (!/^example-\d+$/.test(note.id) || note.lastModified !== note.createdAt)
      return note;
    const i = Number(note.id.slice(8));
    const sample = examples[locale][i];
    if (!sample) return note;
    const [notebookTag, title, content] = sample;
    return { ...note, notebookTag, title, content };
  });
}
