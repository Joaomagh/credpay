# Ícones do CredPay

Biblioteca própria de 17 ícones de traço, desenhados do zero com a skill
[generate-icons](https://github.com/sergiobanhos/generate-icons) (MIT) a partir dos tokens de `src/styles.css`.

- `icon-style.json`: estilo e o motivo de cada decisão (traço 1,7, pontas arredondadas, cores dos tokens).
- `icons.json`: os desenhos, como formas na grade 24.
- `generate.mjs`: gera `src/app/icon-shapes.ts`, que o componente `cp-icon` usa.

Para adicionar ou mudar um ícone: edite `icons.json`, valide com o `validate.py` da skill e rode
`node icons/generate.mjs` dentro de `frontend/`. Não edite `icon-shapes.ts` à mão.
