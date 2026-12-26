# Checklist pubblicazione (niente è ancora pubblicato/inviato)

- [x] Nome repo: `airstudio-android` (app: AirStudio)
- [x] Account GitHub: `Nessunissimo`
- [ ] Identità commit (nome/email pubblici da confermare)
- [x] Link discussions in `.github/ISSUE_TEMPLATE/config.yml` aggiornato a Nessunissimo
- [ ] Discussions abilitate; labels: bug, enhancement, maintenance, tester
- [ ] Branch protection su main: PR + CI verde obbligatorie, niente force-push
- [ ] Release APK: chiave di firma dedicata fuori repo, SHA-256 pubblicato
- [ ] Screenshot puliti: home/EQ/controlli, nomi modello abbreviati, nessun seriale/MAC; **niente pagina firmware ULTRA come vetrina, niente promesse iCloud/Find My/chimes Apple**
- [x] Identità indipendente AirStudio Android; backup privato locale sorgenti MIT ripulite fuori repo (piano B, non pubblicato)
- [ ] README: link release/discussions reali, versione corrente
- [ ] Secret AI triage (opzionale, solo se il maintainer lo configura)
- [x] Decisione Diego: niente issue upstream prima; pubblichiamo noi e link su Reddit
- [ ] Post Reddit (docs/announcement-reddit.md) solo dopo repo pubblica e approvazione finale testo/account
- [x] Repo solo file UTF-8: icone launcher PNG non committate, copiate a build time da upstream pinnato (`studio-icon-512.png`/`studio-icon-maskable-512.png`) e gitignorate
- [ ] Verifica finale: nessun firmware/chiave/asset vietato in repo e APK

**Gate finale:** NON pubblicare finché Diego non approva testo esatto, account `Nessunissimo`, nome repo e release APK pulito.
