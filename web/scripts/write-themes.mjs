import fs from "node:fs";
const themes = JSON.parse(fs.readFileSync(process.argv[2], "utf8"));
const out = `export const THEMES = ${JSON.stringify(themes, null, 1)};
`;
fs.writeFileSync(new URL("../public/js/themes-data.js", import.meta.url), out);
console.log(themes.length + " thèmes");
