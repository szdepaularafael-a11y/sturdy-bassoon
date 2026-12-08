# NOVA ARCHIVE X 2.0 — NEXUS NEURAL FILEFORGE (projeto novo)

Tudo está dentro desta pasta única `NovaArchiveX/`.

## Status honesto
- **Não compilado por mim** (o ambiente de criação não tem Android SDK). A compilação e os testes rodam no GitHub Actions; se falhar, envie o log.
- **Não é uma modificação do ZArchiver.** O ZArchiver é um app compilado e ofuscado; este é um app novo, independente.

## O que existe (código real + testes JUnit)
| Módulo | Estado |
|---|---|
| FormatRegistry (assinatura por magic bytes, extensão = evidência fraca) | IMPLEMENTADO (testado no CI) |
| Hashing SHA-256, Artefatos "fantasma" (id persistente, CONNECTED/MODIFIED/DISCONNECTED, reconexão por hash) | IMPLEMENTADO (testado no CI) |
| ArchiveEngine ZIP/APK/JAR (listar, extrair com proteção zip-slip e limite, testar CRC, resumo de APK) | IMPLEMENTADO (testado no CI) |
| FileOps não destrutivo (lixeira + diário + desfazer, snapshot) | IMPLEMENTADO (testado no CI) |
| NAL: lexer, parser com diagnósticos de linha, executor com sandbox de caminho e política de escrita | IMPLEMENTADO (testado no CI) |
| GLB: validação de cabeçalho | IMPLEMENTADO (testado no CI) |
| UI nativa: navegador de arquivos, menu de ações, console NAL, tela de artefatos | IMPLEMENTADO, AGUARDANDO TESTE NO APARELHO |
| 7z/RAR/GZIP: reconhecidos, **não extraídos** | PARCIAL |
| Visualização 3D, gêmeos digitais com diff, container .nova, Universal IR, transformadores C#/Kotlin, ModEngine, AndroidArtifactLab | PLANEJADO |
| Modificar o ZArchiver | BLOQUEADO (sem código-fonte; DEX ofuscado) |

## Compilar (pelo celular)
Envie o zip e o `build_nova.yml` (veja instruções no chat) ou, num PC, o conteúdo desta pasta para um repositório; rode *Actions → Build NOVA ARCHIVE X*; baixe `NOVA-ARCHIVE-X-debug-apk`.
