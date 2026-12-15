# Ícones do CredPay

Biblioteca própria de 17 ícones de traço, desenhados do zero com a skill
[generate-icons](https://github.com/sergiobanhos/generate-icons) (MIT) a partir dos tokens de `src/styles.css`.

- `icon-style.json`: estilo e o motivo de cada decisão (traço 1,7, pontas arredondadas, cores dos tokens).
- `icons.json`: os desenhos, como formas na grade 24.
- `src/app/icon-shapes.ts` lê `icons.json` no build; o componente `cp-icon` desenha as formas.

Para adicionar ou mudar um ícone: edite `icons.json` (só `path`, `circle` e `rect`) e valide com o
`validate.py` da skill. O build já usa a versão nova.
