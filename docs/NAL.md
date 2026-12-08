# NAL — NEXUS ARTIFACT LANGUAGE (v1)
Uma instrução por linha; `#` inicia comentário; argumentos entre aspas.
`artifact "n"` `source "p"` `target "p"` `detect` `hash` `list` `extract ["dir"]` `verify` `apk` `glb` `track ["n"]` `snapshot` `report` `end`
- Caminhos ficam restritos à área concedida (armazenamento compartilhado). `extract` e `snapshot` exigem "Executar (com escrita)".
- Não existe instrução de shell. Erros trazem número da linha.
