// El compilador qjsc que usa "zeus preview" no acepta un campo de clase llamado "set" (zml 0.0.50).
// Se pasa al constructor, que es equivalente. Corre solo despues de cada npm install.
const fs = require('fs'), path = require('path')
const dist = path.join(__dirname, 'node_modules/@zeppos/zml/dist')
for (const f of fs.readdirSync(dist, { recursive: true })) {
  const p = path.join(dist, f)
  if (!p.endsWith('.js')) continue
  const antes = fs.readFileSync(p, 'utf8')
  const despues = antes.replace(/class\{(?:set|\['set'\])=(?:\/\*.*?\*\/ ?)?new Set;/g, 'class{constructor(){this.set=new Set}')
  if (antes !== despues) { fs.writeFileSync(p, despues); console.log('ajustado', f) }
}
