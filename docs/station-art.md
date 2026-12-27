# Station artwork

The [local station marks](../app/src/main/assets/stations/) are small identifiers for the private TV guide. Each filename is the stable [catalog](../app/src/main/assets/channels.json) ID plus `.webp`. The app does not download artwork or need an image library at runtime.

## Sources and rights

- **TV Logos:** [tv-logo/tv-logos, snapshot d32e347b](https://github.com/tv-logo/tv-logos/tree/d32e347bb7c4c640dceec23957802ad9182f58a6). Its [README](https://github.com/tv-logo/tv-logos/blob/d32e347bb7c4c640dceec23957802ad9182f58a6/README.md) references [CC BY-SA](https://creativecommons.org/licenses/by-sa/4.0/) and [CC BY-NC-SA](https://creativecommons.org/licenses/by-nc-sa/4.0/) without assigning a particular license or version to each mark. These links explain the license families, not a blanket grant. Credit goes to the original designers, broadcasters and project contributors.
- **IPTV-org:** the [logo index](https://iptv-org.github.io/api/logos.json) supplied links to the identified public station artwork. [CC0](https://github.com/iptv-org/database/blob/master/LICENSE) applies to the directory data, not automatically to the images it references.
- **Wikimedia Commons:** links in the table lead to individual file pages for source attribution, copyright notices and trademark information. Other rows link directly to the publisher, service or source file.
- Broadcaster, program and service marks remain the property of their respective owners. These images are not covered by the application code license. No sponsorship, distribution rights or permission to rebroadcast is implied. Check the applicable brand and license terms before redistributing the artwork.

## Packaging

Each mark was manually matched against the lineup and checked against a dark guide background. The selected files were converted offline using Sharp 0.34.5: rasterize vector sources where necessary, trim transparent margins, keep the aspect ratio within 128 × 76 pixels and encode as WebP without metadata. Alpha masks render the original silhouette in white for contrast. MUX badges were tightly cropped from the provider’s thumbnails. Rectangular brand tiles retain their own backgrounds. This catalog snapshot contains 77 files (92,322 bytes).

## Per-station credits

| ID | Station | Artwork source | Preparation |
| --- | --- | --- | --- |
| `gma` | GMA 7 | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/philippines/gma-ph.png) | Scaled |
| `inc-tv` | INC TV | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/philippines/inc-tv-ph.png) | White alpha mask |
| `filamtv` | FilAmTV | [IPTV-org listing](https://i.imgur.com/nRiApdI.png) | Scaled |
| `hope-ph` | Hope Channel PH | [IPTV-org listing](https://i.imgur.com/LB2vmMt.png) | White wordmark |
| `tfc` | The Filipino Channel | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-states/tfc-us.png) | Scaled |
| `cinema-one` | Cinema One Global | [IPTV-org listing](https://i.imgur.com/zN8mfDR.png) | Monochrome alpha mask |
| `smni` | SMNI | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/philippines/smni-ph.png) | Scaled |
| `mindanow` | MindaNow Network | [MindaNow Network](https://mindanownetwork.com/wp-content/uploads/2024/11/Mindanow-Network-Logo-Vertical.png) | Scaled |
| `cctn47` | CCTN 47 Cebu | [IPTV-org listing](https://i.imgur.com/IFpAmvW.png) | Scaled |
| `vegas-life` | Vegas Life TV | [IPTV-org listing](https://i.imgur.com/G7lONcu.png) | Scaled |
| `abante` | Abante News TV | [IPTV-org listing](https://i.imgur.com/1h0XQlb.png) | Scaled |
| `bnc` | Bilyonaryo News | [Bilyonaryo News Channel](https://bnc.bilyonaryo.com/wp-content/uploads/2026/10/bnc_logo_white_transparent.png) | Scaled |
| `mux-juan` | MUX Juan | [GIA TV](https://gia.tv/streams/pstream/209323.png) | Cropped from station badge |
| `inc-radio-tv` | INC Radio TV | [IPTV-org listing](https://i.imgur.com/y2Nrr68.png) | White alpha mask |
| `mux-sports` | MUX Sports | [GIA TV](https://gia.tv/streams/pstream/209395.png) | Cropped from station badge |
| `cltv36` | CLTV36 | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/philippines/cltv-ph.png) | Scaled |
| `al-jazeera` | Al Jazeera English | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-kingdom/aljazeera-uk.png) | Scaled |
| `dw` | DW News | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/international/dw-int.png) | White alpha mask |
| `cna` | CNA | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/international/cna-int.png) | Scaled |
| `france24` | France 24 English | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/international/france-24-int.png) | Scaled |
| `nhk-world` | NHK World Japan | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/international/nhk-world-japan-int.png) | Scaled |
| `bloomberg` | Bloomberg TV Asia | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-states/bloomberg-television-us.png) | Scaled |
| `abc-us` | ABC News Live US | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-states/abc-news-live-light-us.png) | Scaled |
| `abc-au` | ABC News Australia | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/australia/abc-news-au.png) | Scaled |
| `reuters` | Reuters TV | [IPTV-org listing](https://i.imgur.com/6eQ2nCJ.png) | White alpha mask |
| `nbc-news` | NBC News NOW | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-states/nbc-news-now-us.png) | Scaled |
| `bbc-news` | BBC News | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-kingdom/bbc-news-uk.png) | Scaled |
| `moviesphere` | MovieSphere | [IPTV-org listing](https://i.imgur.com/0sfk3yp.png) | Scaled |
| `hbo-asia` | HBO Asia | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/philippines/hbo-ph.png) | Scaled |
| `cinemax-asia` | Cinemax Asia | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/philippines/cinemax-ph.png) | Scaled |
| `great-movies` | GREAT! movies | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-kingdom/great-movies-uk.png) | Scaled |
| `artflix` | ARTFLIX Movie Classics | [IPTV-org listing](https://i.imgur.com/5pOZQB4.png) | Scaled |
| `grjngo` | Grjngo Western Movies | [IPTV-org listing](https://i.imgur.com/wFqhK3p.png) | Scaled |
| `amc-thrillers` | AMC Thrillers | [IPTV-org listing](https://i.imgur.com/EVD0aIt.png) | Scaled |
| `hbo-boxing` | HBO Boxing | [HBO](https://static.hbo.com/content/dam/hbodata/sports/boxing/series_logos_HBO_boxing.jpg) | Monochrome alpha mask |
| `glory` | GLORY Kickboxing | [IPTV-org listing](https://i.imgur.com/tS7Ub7i.png) | Scaled |
| `premier-sports-ph` | Premier Sports PH | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/philippines/premier-sports-ph.png) | Scaled |
| `nba` | NBA TV | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-states/nba-tv-icon-us.png) | Scaled |
| `fifa` | FIFA+ | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:FIFA%2B_%282025%29.svg) | Scaled |
| `bein-xtra` | beIN SPORTS XTRA | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-states/bein-sports-xtra-us.png) | Scaled |
| `pga-tour` | PGA TOUR | [IPTV-org listing](https://i.imgur.com/J0TY9dG.png) | Scaled |
| `pfl-mma` | PFL MMA | [Plex (IPTV-org)](https://provider-static.plex.tv/epg/cms/production/96dd0531-b500-4bd4-93ca-763cbf46defe/1500x1000_PFL_SHIELD_DARK_BG_-_Allie_Dinsmore.png) | Scaled |
| `one-championship` | ONE Championship | [ONE Championship](https://cdn.onefc.com/wp-content/uploads/2020/01/ONE_logo-1024-w.png) | Monochrome alpha mask |
| `fubo` | Fubo Sports | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-states/fubo-sports-network-us.png) | Scaled |
| `premier-sports-2-ph` | Premier Sports 2 PH | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/philippines/premier-sports-2-ph.png) | Scaled |
| `tap-sports-ph` | TAP Sports PH | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/philippines/tap-sports-ph.png) | Scaled |
| `red-bull` | Red Bull TV | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/international/red-bull-tv-int.png) | Scaled |
| `warner-asia` | Warner TV Asia | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/philippines/warner-tv-ph.png) | Scaled |
| `mr-bean` | Mr Bean | [Mr Bean / Banijay (IPTV-org)](https://d2yv6y0n3qsl5c.cloudfront.net/MBEANP/MrBeanLiveAction-LG_LOGO_800x200.png) | Scaled |
| `game-show` | Game Show Central | [IPTV-org listing](https://i.imgur.com/Uuc5h1s.png) | Scaled |
| `asiancrush` | AsianCrush | [IPTV-org listing](https://i.imgur.com/hW6z1RG.png) | Scaled |
| `metv` | MeTV | [MeTV](https://www.metv.com/images/metv_logo.png) | Scaled |
| `top-gear` | Top Gear | [IPTV-org listing](https://i.imgur.com/S6Su6QH.png) | Scaled |
| `abc-network` | ABC US | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-states/abc-us.png) | Scaled |
| `cartoon-network` | Cartoon Network Asia HD | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/international/cartoon-network-int.png) | Scaled |
| `tom-jerry` | Tom and Jerry | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Tom_and_Jerry_logo.svg) | Scaled |
| `disney-jr` | Disney Junior | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:2024_Disney_Jr._Logo.svg) | Scaled |
| `disney-channel` | Disney Channel | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/international/disney-channel-int.png) | Scaled |
| `metv-toons` | MeTV Toons | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:MeTV_Toons.png) | Scaled |
| `retrocrush` | RetroCrush | [IPTV-org listing](https://i.imgur.com/M40b4YI.png) | Scaled |
| `kartoon` | Kartoon Channel! | [IPTV-org listing](https://i.imgur.com/1luzP3T.png) | Scaled |
| `cartoonito` | Cartoonito Asia | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-states/cartoonito-us.png) | Scaled |
| `nickelodeon` | Nickelodeon | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-states/nickelodeon-us.png) | Scaled |
| `nick-jr` | Nick Jr. | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-states/nick-jr-us.png) | Scaled |
| `moonbug` | Moonbug Kids | [IPTV-org listing](https://i.imgur.com/auecTS3.png) | White alpha mask |
| `pbs-kids` | PBS KIDS | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:PBS_Kids_logo_%282022%29.svg) | Scaled |
| `nicktoons` | Nicktoons | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Nicktoons_Logo_2023.svg) | Scaled |
| `disney-xd` | Disney XD | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-states/disney-xd-us.png) | Scaled |
| `boomerang` | Boomerang | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/united-states/boomerang-us.png) | Scaled |
| `cartoon-cartoons` | Cartoon Cartoons | [Cartoon Cartoons](https://cartooncartoons.thatsoretro.com/logo) | Scaled |
| `living-asia` | Living Asia | [IPTV-org listing](https://i.imgur.com/q3UToRM.png) | Scaled |
| `wildearth` | WildEarth | [IPTV-org listing](https://i.imgur.com/Vhv5gjN.png) | Scaled |
| `cgtn-doc` | CGTN Documentary | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/international/cgtn-documentary-int.png) | Scaled |
| `bbc-earth` | BBC Earth | [TV Logos](https://raw.githubusercontent.com/tv-logo/tv-logos/d32e347bb7c4c640dceec23957802ad9182f58a6/countries/australia/bbc-earth-au.png) | Scaled |
| `history-hit` | History Hit | [IPTV-org listing](https://i.imgur.com/ulHoqlP.png) | Scaled |
| `curiosity` | Curiosity Now | [IPTV-org listing](https://i.imgur.com/gJ9eMaG.png) | Scaled |
| `journy` | Journy | [IPTV-org listing](https://i.imgur.com/1JNrLxq.png) | Monochrome alpha mask |
