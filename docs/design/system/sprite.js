/* =====================================================================
   mediplanner - planche d'images commune (source unique)
   Icônes, mascottes, comprimés, gribouillis et filtre "trait tremblé".
   - Dans une maquette : <script src="../system/sprite.js"></script> juste après <body>,
     puis <svg><use href="#i-stock"/></svg>.
   - Pour Android : `node docs/design/tools/export-assets.mjs` génère un SVG par image
     dans docs/design/assets/, à importer comme Vector Drawable.
   Règles de dessin : viewBox 24 pour les icônes, trait 2 arrondi, couleur currentColor.
   ===================================================================== */
const MP_SPRITE = String.raw`<svg xmlns="http://www.w3.org/2000/svg" width="0" height="0" style="position:absolute" aria-hidden="true"><defs>

<filter id="wobble" x="-5%" y="-5%" width="110%" height="110%">
  <feTurbulence type="fractalNoise" baseFrequency="0.035" numOctaves="2" seed="7" result="n"/>
  <feDisplacementMap in="SourceGraphic" in2="n" scale="3.2" xChannelSelector="R" yChannelSelector="G"/>
</filter>

<!-- ============ icônes (24, trait 2) ============ -->
<!-- navigation -->
<symbol id="i-today" viewBox="0 0 24 24"><g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="4.4"/><path d="M12 2.6v2.6M12 18.8v2.6M2.6 12h2.6M18.8 12h2.6M5.3 5.3l1.8 1.8M16.9 16.9l1.8 1.8M5.3 18.7l1.8-1.8M16.9 7.1l1.8-1.8"/></g></symbol>
<symbol id="i-stock" viewBox="0 0 24 24"><g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3.5 8.2 12 4l8.5 4.2v8.6L12 21l-8.5-4.2z"/><path d="M3.5 8.2 12 12.4l8.5-4.2M12 12.4V21"/></g></symbol>
<symbol id="i-stock-alert" viewBox="0 0 24 24"><path d="M3.5 8.2 12 4l8.5 4.2v8.6L12 21l-8.5-4.2z" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/><path d="M12 8.6v6" stroke="currentColor" stroke-width="2.6" stroke-linecap="round"/><circle cx="12" cy="17.6" r="1.4" fill="currentColor"/></symbol>
<symbol id="i-pharma" viewBox="0 0 24 24"><path d="M9.2 3.5h5.6v5.7h5.7v5.6h-5.7v5.7H9.2v-5.7H3.5V9.2h5.7z" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/></symbol>
<symbol id="i-histo" viewBox="0 0 24 24"><g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4.2 12a7.8 7.8 0 1 0 2.3-5.5"/><path d="M3.5 3.8v3.7h3.7M12 7.6V12l3 2"/></g></symbol>
<!-- notification de prise : la mascotte gélule en une seule couleur, Android ne garde que la transparence -->
<symbol id="i-gelule" viewBox="0 0 24 24"><g transform="rotate(-24 12 12)"><path fill="currentColor" fill-rule="evenodd" d="M12 5.4H7.1a6.6 6.6 0 0 0 0 13.2H12zM7.7 11.6a1.5 1.5 0 1 0 3 0 1.5 1.5 0 1 0-3 0z"/><path fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round" d="M12 6.4h4.9a5.6 5.6 0 0 1 0 11.2H12z"/><path fill="currentColor" d="M13.9 11.8a1.4 1.4 0 1 0 2.8 0 1.4 1.4 0 1 0-2.8 0z"/></g></symbol>
<!-- moments -->
<symbol id="i-matin" viewBox="0 0 24 24"><g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 18h18M7 18a5 5 0 0 1 10 0M12 5.5v3M5.6 10.4l1.8 1.4M18.4 10.4l-1.8 1.4"/></g></symbol>
<symbol id="i-sun" viewBox="0 0 24 24"><g fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><circle cx="12" cy="12" r="4.2"/><path d="M12 3v2.2M12 18.8V21M3 12h2.2M18.8 12H21"/></g></symbol>
<symbol id="i-soir" viewBox="0 0 24 24"><g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 18h18M7 18a5 5 0 0 1 10 0M12 4.5v5M9.5 7.2 12 9.6l2.5-2.4"/></g></symbol>
<symbol id="i-moon" viewBox="0 0 24 24"><path d="M19.5 14.6A8 8 0 0 1 9.4 4.5a8 8 0 1 0 10.1 10.1z" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linejoin="round"/></symbol>
<!-- objets du domaine -->
<symbol id="i-box" viewBox="0 0 24 24"><g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="3.5" y="7" width="17" height="12.5" rx="2.5"/><path d="M8 7V5.3c0-1 .8-1.8 1.8-1.8h4.4c1 0 1.8.8 1.8 1.8V7M12 10.5v5.5M9.2 13.2h5.6"/></g></symbol>
<symbol id="i-doc" viewBox="0 0 24 24"><g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M6 3.5h8.5l4 4V20.5H6z"/><path d="M14.5 3.5v4h4M9 12h6M9 15.5h4.5"/></g></symbol>
<symbol id="i-pilulier" viewBox="0 0 24 24"><g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="2.8" y="7" width="18.4" height="10.5" rx="3"/><path d="M7.4 7v10.5M12 7v10.5M16.6 7v10.5M2.8 10.2h18.4"/></g></symbol>
<symbol id="i-scan" viewBox="0 0 24 24"><g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 8V5.5C4 4.7 4.7 4 5.5 4H8M16 4h2.5c.8 0 1.5.7 1.5 1.5V8M20 16v2.5c0 .8-.7 1.5-1.5 1.5H16M8 20H5.5C4.7 20 4 19.3 4 18.5V16"/></g><path d="M8 8h3v3H8zM13 8h3v2h-3zM8 13h2v3H8zM12 12h4v4h-4z" fill="currentColor"/></symbol>
<symbol id="i-bell" viewBox="0 0 24 24"><g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M6 16.5V11a6 6 0 0 1 12 0v5.5l1.6 2H4.4z"/><path d="M10 21c.6.7 1.2 1 2 1s1.4-.3 2-1"/></g></symbol>
<symbol id="i-calendar" viewBox="0 0 24 24"><g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="4" y="5.5" width="16" height="15" rx="2.5"/><path d="M4 10h16M8.5 3.5v4M15.5 3.5v4"/></g></symbol>
<symbol id="i-settings" viewBox="0 0 24 24"><g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M4 7h9M17.5 7H20M4 17h2.5M11 17h9"/><circle cx="15" cy="7" r="2.3"/><circle cx="8.8" cy="17" r="2.3"/></g></symbol>
<!-- actions -->
<symbol id="i-check" viewBox="0 0 24 24"><path d="M4 13.5c2 1.6 3.6 3.4 5 5.6C11.6 13 15.8 8 20.5 4.5" fill="none" stroke="currentColor" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"/></symbol>
<symbol id="i-plus" viewBox="0 0 24 24"><path d="M12 4.5v15M4.5 12.2h15" fill="none" stroke="currentColor" stroke-width="2.8" stroke-linecap="round"/></symbol>
<symbol id="i-minus" viewBox="0 0 24 24"><path d="M4.5 12.2c5-.3 10-.3 15 0" fill="none" stroke="currentColor" stroke-width="2.8" stroke-linecap="round"/></symbol>
<symbol id="i-close" viewBox="0 0 24 24"><path d="M6 6.2c4 3.6 8 7.6 12 11.6M18 6c-4.2 4-8 8-12 12" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round"/></symbol>
<symbol id="i-chev" viewBox="0 0 24 24"><path d="M6 9.5c2.2 1.8 4 3.7 6 6 1.9-2.4 3.8-4.3 6-6" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"/></symbol>
<symbol id="i-arrow" viewBox="0 0 24 24"><path d="M3.5 12.4c5.4-.3 10.8-.5 16-.2M14 6.5c2.2 1.8 4 3.6 6 5.8-2 2-3.9 3.6-6.1 5.4" fill="none" stroke="currentColor" stroke-width="2.8" stroke-linecap="round" stroke-linejoin="round"/></symbol>
<symbol id="i-edit" viewBox="0 0 24 24"><g fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 20l1-4.5L15.5 5a2.1 2.1 0 0 1 3 3L8 18.5z"/><path d="M13.5 7l3 3"/></g></symbol>

<!-- ============ comprimés (32), couleur --a / --b ============ -->
<symbol id="p-oval" viewBox="0 0 32 32"><g transform="rotate(-30 16 16)"><ellipse cx="16" cy="16" rx="12" ry="7.5" fill="var(--a,#FFFFFF)" stroke="#16140F" stroke-width="2.4"/><path d="M16 9v14" stroke="#16140F" stroke-width="1.6" opacity=".5"/></g></symbol>
<symbol id="p-round" viewBox="0 0 32 32"><circle cx="16" cy="16" r="10.5" fill="var(--a,#FFFFFF)" stroke="#16140F" stroke-width="2.4"/><path d="M8.5 16h15" stroke="#16140F" stroke-width="1.6" opacity=".5"/></symbol>
<symbol id="p-caps" viewBox="0 0 32 32"><g transform="rotate(-35 16 16)" stroke="#16140F" stroke-width="2.4" stroke-linejoin="round"><path d="M16 9.5H10a6.5 6.5 0 0 0 0 13h6z" fill="var(--a,#FF6B5B)"/><path d="M16 9.5h6a6.5 6.5 0 0 1 0 13h-6z" fill="var(--b,#FFFFFF)"/></g></symbol>
<symbol id="p-half" viewBox="0 0 32 32"><path d="M5 19a11 11 0 0 1 22 0z" fill="var(--a,#FF8A3D)" stroke="#16140F" stroke-width="2.4" stroke-linejoin="round"/><path d="M8 24h16" stroke="#16140F" stroke-width="2" stroke-dasharray="2 3" stroke-linecap="round"/></symbol>
<symbol id="p-sachet" viewBox="0 0 32 32"><path d="M8 5h16l-1 3 1 3v16H8V11l1-3z" fill="var(--a,#7FE0C2)" stroke="#16140F" stroke-width="2.4" stroke-linejoin="round"/><path d="M8 11h16M12 17h8" stroke="#16140F" stroke-width="2" stroke-linecap="round"/></symbol>

<!-- ============ gribouillis (décor, jamais porteurs de sens) ============ -->
<symbol id="d-sparkle" viewBox="0 0 40 40"><path d="M20 3c1.2 8.6 4.6 13.6 16 17-11.3 3.1-14.8 8.3-16 17-1.6-8.7-5-13.9-16-17C15 16.7 18.6 11.6 20 3z" fill="none" stroke="#16140F" stroke-width="2.6" stroke-linejoin="round"/></symbol>
<symbol id="d-star" viewBox="0 0 40 40"><path d="M20 4v32M5 12l30 16M35 12 5 28" stroke="#16140F" stroke-width="3" stroke-linecap="round"/></symbol>
<symbol id="d-loop" viewBox="0 0 120 60"><path d="M4 44c14-2 22-10 26-22 3-10-8-14-12-6-5 11 9 20 22 18 16-2 22-18 34-20 10-1 12 10 4 13-9 3-12-9-4-15 10-8 26-2 40 6" fill="none" stroke="#16140F" stroke-width="2.6" stroke-linecap="round"/></symbol>
<symbol id="d-heart" viewBox="0 0 40 40"><path d="M20 34C9 26 3 19 5 12c2-6 10-8 15 0 4-8 13-6 15 0 2 7-4 14-15 22z" fill="none" stroke="#16140F" stroke-width="2.6" stroke-linejoin="round"/></symbol>

<!-- ============ mascottes (160) : un corps + un visage par humeur ============
     <svg viewBox="0 0 160 160"><use href="#m-caps"/><use href="#m-caps-inquiete"/></svg>
     Humeurs : attente, inquiete, contente. Changer d'humeur = changer le href du 2e <use>. -->
<symbol id="m-caps" viewBox="0 0 160 160">
  <g stroke="#16140F" stroke-width="4" stroke-linecap="round" stroke-linejoin="round">
    <path d="M28 108c-5-7-8-16-7-26 3-18 26-26 40-22" fill="none"/>
    <path d="M132 52c5 7 8 16 7 26" fill="none"/>
    <g transform="rotate(-24 80 80)">
      <path d="M80 50H54a30 30 0 0 0 0 60h26z" fill="var(--a,#FF6B5B)"/>
      <path d="M80 50h26a30 30 0 0 1 0 60H80z" fill="var(--b,#FFFFFF)"/>
      <path d="M44 60c-6 5-8 12-7 18" fill="none" stroke="#FFFFFF" stroke-width="5" opacity=".9"/>
    </g>
  </g>
</symbol>
<symbol id="m-caps-attente" viewBox="0 0 160 160"><g><circle cx="66" cy="84" r="6" fill="#16140F"/><circle cx="96" cy="72" r="6" fill="#16140F"/><circle cx="68" cy="82" r="2" fill="#FFFFFF"/><circle cx="98" cy="70" r="2" fill="#FFFFFF"/><path d="M76 96c4 3 9 2 12-2" fill="none" stroke="#16140F" stroke-width="3.5" stroke-linecap="round"/></g></symbol>
<symbol id="m-caps-inquiete" viewBox="0 0 160 160"><g><circle cx="66" cy="86" r="6" fill="#16140F"/><circle cx="96" cy="74" r="6" fill="#16140F"/><path d="M57 74l12-3M88 64l11 1" stroke="#16140F" stroke-width="3.5" stroke-linecap="round"/><path d="M76 101c3-4 8-6 13-4" fill="none" stroke="#16140F" stroke-width="3.5" stroke-linecap="round"/></g></symbol>
<symbol id="m-caps-contente" viewBox="0 0 160 160"><g fill="none" stroke="#16140F" stroke-width="4" stroke-linecap="round"><path d="M58 86c3-6 9-7 13-2M88 74c3-6 9-7 13-2"/><path d="M72 96c6 9 18 8 22-4"/></g></symbol>
<symbol id="m-tab" viewBox="0 0 160 160">
  <g stroke="#16140F" stroke-width="4" stroke-linecap="round" stroke-linejoin="round">
    <ellipse cx="80" cy="84" rx="58" ry="54" fill="var(--a,#8C95E3)"/>
    <path d="M30 70c16-6 34-8 52-8" fill="none" opacity=".5"/>
    <path d="M44 116l-8 18M116 116l8 18" fill="none"/>
  </g>
</symbol>
<symbol id="m-tab-attente" viewBox="0 0 160 160"><g><circle cx="64" cy="88" r="6" fill="#16140F"/><circle cx="98" cy="88" r="6" fill="#16140F"/><circle cx="66" cy="86" r="2" fill="#FFFFFF"/><circle cx="100" cy="86" r="2" fill="#FFFFFF"/><path d="M74 104c4 3 10 3 14 0" fill="none" stroke="#16140F" stroke-width="3.5" stroke-linecap="round"/></g></symbol>
<symbol id="m-tab-inquiete" viewBox="0 0 160 160"><g><circle cx="64" cy="90" r="6" fill="#16140F"/><circle cx="98" cy="90" r="6" fill="#16140F"/><path d="M55 78l12-4M93 74l12 4" stroke="#16140F" stroke-width="3.5" stroke-linecap="round"/><path d="M73 110c4-5 12-5 16 0" fill="none" stroke="#16140F" stroke-width="3.5" stroke-linecap="round"/></g></symbol>
<symbol id="m-tab-contente" viewBox="0 0 160 160"><g fill="none" stroke="#16140F" stroke-width="4" stroke-linecap="round"><path d="M56 90c3-6 10-7 14-1M90 90c3-6 10-7 14-1"/><path d="M68 102c7 11 22 10 26-1"/></g></symbol>

</defs></svg>`;

if (typeof document !== 'undefined') {
  document.body.insertAdjacentHTML('afterbegin', MP_SPRITE);
}
if (typeof module !== 'undefined') module.exports = { MP_SPRITE };
