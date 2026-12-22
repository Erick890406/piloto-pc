"use strict";
/* Piloto-PC — cliente web sin dependencias.
   Habla el protocolo v1 (docs/protocolo.md) por WebSocket en /ws del puerto
   19513: pair con código de 6 dígitos, token de sesión web en sessionStorage,
   acciones JSON con id creciente y frames JPEG de empuje (id 0).
   Abierto como archivo (file:) no hay servidor: se muestra desconectado y
   ninguna acción finge funcionar. */

/* ---------- Iconos SVG propios (trazo 2.8 sobre viewBox 24) ---------- */
/* Iconos Phosphor duotone (MIT, ver THIRD-PARTY-NOTICES.md): solo los usados. */
const FOSFORO = {"mouse": "<path d=\"M200,112v64a56,56,0,0,1-56,56H112a56,56,0,0,1-56-56V112Z\" opacity=\"0.2\"/><path d=\"M144,16H112A64.07,64.07,0,0,0,48,80v96a64.07,64.07,0,0,0,64,64h32a64.07,64.07,0,0,0,64-64V80A64.07,64.07,0,0,0,144,16Zm48,64v24H136V32h8A48.05,48.05,0,0,1,192,80ZM112,32h8v72H64V80A48.05,48.05,0,0,1,112,32Zm32,192H112a48.05,48.05,0,0,1-48-48V120H192v56A48.05,48.05,0,0,1,144,224Z\"/>", "trackpad": "<path d=\"M200,112v64a56,56,0,0,1-56,56H112a56,56,0,0,1-56-56V112Z\" opacity=\"0.2\"/><path d=\"M144,16H112A64.07,64.07,0,0,0,48,80v96a64.07,64.07,0,0,0,64,64h32a64.07,64.07,0,0,0,64-64V80A64.07,64.07,0,0,0,144,16Zm48,64v24H136V32h8A48.05,48.05,0,0,1,192,80ZM112,32h8v72H64V80A48.05,48.05,0,0,1,112,32Zm32,192H112a48.05,48.05,0,0,1-48-48V120H192v56A48.05,48.05,0,0,1,144,224Z\"/>", "keyboard": "<path d=\"M232,64V192a8,8,0,0,1-8,8H32a8,8,0,0,1-8-8V64a8,8,0,0,1,8-8H224A8,8,0,0,1,232,64Z\" opacity=\"0.2\"/><path d=\"M224,48H32A16,16,0,0,0,16,64V192a16,16,0,0,0,16,16H224a16,16,0,0,0,16-16V64A16,16,0,0,0,224,48Zm0,144H32V64H224V192Zm-16-64a8,8,0,0,1-8,8H56a8,8,0,0,1,0-16H200A8,8,0,0,1,208,128Zm0-32a8,8,0,0,1-8,8H56a8,8,0,0,1,0-16H200A8,8,0,0,1,208,96ZM72,160a8,8,0,0,1-8,8H56a8,8,0,0,1,0-16h8A8,8,0,0,1,72,160Zm96,0a8,8,0,0,1-8,8H96a8,8,0,0,1,0-16h64A8,8,0,0,1,168,160Zm40,0a8,8,0,0,1-8,8h-8a8,8,0,0,1,0-16h8A8,8,0,0,1,208,160Z\"/>", "screen": "<path d=\"M224,64V176a16,16,0,0,1-16,16H48a16,16,0,0,1-16-16V64A16,16,0,0,1,48,48H208A16,16,0,0,1,224,64Z\" opacity=\"0.2\"/><path d=\"M208,40H48A24,24,0,0,0,24,64V176a24,24,0,0,0,24,24H208a24,24,0,0,0,24-24V64A24,24,0,0,0,208,40Zm8,136a8,8,0,0,1-8,8H48a8,8,0,0,1-8-8V64a8,8,0,0,1,8-8H208a8,8,0,0,1,8,8Zm-48,48a8,8,0,0,1-8,8H96a8,8,0,0,1,0-16h64A8,8,0,0,1,168,224Z\"/>", "monitor": "<path d=\"M224,64V176a16,16,0,0,1-16,16H48a16,16,0,0,1-16-16V64A16,16,0,0,1,48,48H208A16,16,0,0,1,224,64Z\" opacity=\"0.2\"/><path d=\"M208,40H48A24,24,0,0,0,24,64V176a24,24,0,0,0,24,24H208a24,24,0,0,0,24-24V64A24,24,0,0,0,208,40Zm8,136a8,8,0,0,1-8,8H48a8,8,0,0,1-8-8V64a8,8,0,0,1,8-8H208a8,8,0,0,1,8,8Zm-48,48a8,8,0,0,1-8,8H96a8,8,0,0,1,0-16h64A8,8,0,0,1,168,224Z\"/>", "game": "<path d=\"M216.86,207.57a28,28,0,0,1-24.66-7.77L150.09,152H172a51.94,51.94,0,0,0,51.2-61h0l16.36,84.17A28,28,0,0,1,216.86,207.57Z\" opacity=\"0.2\"/><path d=\"M176,112H152a8,8,0,0,1,0-16h24a8,8,0,0,1,0,16ZM104,96H96V88a8,8,0,0,0-16,0v8H72a8,8,0,0,0,0,16h8v8a8,8,0,0,0,16,0v-8h8a8,8,0,0,0,0-16ZM241.48,200.65a36,36,0,0,1-54.94,4.81c-.12-.12-.24-.24-.35-.37L146.48,160h-37L69.81,205.09l-.35.37A36.08,36.08,0,0,1,44,216,36,36,0,0,1,8.56,173.75a.68.68,0,0,1,0-.14L24.93,89.52A59.88,59.88,0,0,1,83.89,40H172a60.08,60.08,0,0,1,59,49.25c0,.06,0,.12,0,.18l16.37,84.17a.68.68,0,0,1,0,.14A35.74,35.74,0,0,1,241.48,200.65ZM172,144a44,44,0,0,0,0-88H83.89A43.9,43.9,0,0,0,40.68,92.37l0,.13L24.3,176.59A20,20,0,0,0,58,194.3l41.92-47.59a8,8,0,0,1,6-2.71Zm59.7,32.59-8.74-45A60,60,0,0,1,172,160h-4.2L198,194.31a20.09,20.09,0,0,0,17.46,5.39,20,20,0,0,0,16.23-23.11Z\"/>", "folder": "<path d=\"M208,88v24H69.77a8,8,0,0,0-7.59,5.47L32,208V64a8,8,0,0,1,8-8H93.33a8,8,0,0,1,4.8,1.6L128,80h72A8,8,0,0,1,208,88Z\" opacity=\"0.2\"/><path d=\"M245,110.64A16,16,0,0,0,232,104H216V88a16,16,0,0,0-16-16H130.67L102.94,51.2a16.14,16.14,0,0,0-9.6-3.2H40A16,16,0,0,0,24,64V208a8,8,0,0,0,8,8H211.1a8,8,0,0,0,7.59-5.47l28.49-85.47A16.05,16.05,0,0,0,245,110.64ZM93.34,64,123.2,86.4A8,8,0,0,0,128,88h72v16H69.77a16,16,0,0,0-15.18,10.94L40,158.7V64Zm112,136H43.1l26.67-80H232Z\"/>", "files": "<path d=\"M208,88v24H69.77a8,8,0,0,0-7.59,5.47L32,208V64a8,8,0,0,1,8-8H93.33a8,8,0,0,1,4.8,1.6L128,80h72A8,8,0,0,1,208,88Z\" opacity=\"0.2\"/><path d=\"M245,110.64A16,16,0,0,0,232,104H216V88a16,16,0,0,0-16-16H130.67L102.94,51.2a16.14,16.14,0,0,0-9.6-3.2H40A16,16,0,0,0,24,64V208a8,8,0,0,0,8,8H211.1a8,8,0,0,0,7.59-5.47l28.49-85.47A16.05,16.05,0,0,0,245,110.64ZM93.34,64,123.2,86.4A8,8,0,0,0,128,88h72v16H69.77a16,16,0,0,0-15.18,10.94L40,158.7V64Zm112,136H43.1l26.67-80H232Z\"/>", "power": "<path d=\"M216,128a88,88,0,1,1-88-88A88,88,0,0,1,216,128Z\" opacity=\"0.2\"/><path d=\"M120,128V48a8,8,0,0,1,16,0v80a8,8,0,0,1-16,0Zm60.37-78.7a8,8,0,0,0-8.74,13.4C194.74,77.77,208,101.57,208,128a80,80,0,0,1-160,0c0-26.43,13.26-50.23,36.37-65.3a8,8,0,0,0-8.74-13.4C47.9,67.38,32,96.06,32,128a96,96,0,0,0,192,0C224,96.06,208.1,67.38,180.37,49.3Z\"/>", "play": "<path d=\"M228.23,134.69,84.15,222.81A8,8,0,0,1,72,216.12V39.88a8,8,0,0,1,12.15-6.69l144.08,88.12A7.82,7.82,0,0,1,228.23,134.69Z\" opacity=\"0.2\"/><path d=\"M232.4,114.49,88.32,26.35a16,16,0,0,0-16.2-.3A15.86,15.86,0,0,0,64,39.87V216.13A15.94,15.94,0,0,0,80,232a16.07,16.07,0,0,0,8.36-2.35L232.4,141.51a15.81,15.81,0,0,0,0-27ZM80,215.94V40l143.83,88Z\"/>", "pause": "<path d=\"M208,48V208a8,8,0,0,1-8,8H160a8,8,0,0,1-8-8V48a8,8,0,0,1,8-8h40A8,8,0,0,1,208,48ZM96,40H56a8,8,0,0,0-8,8V208a8,8,0,0,0,8,8H96a8,8,0,0,0,8-8V48A8,8,0,0,0,96,40Z\" opacity=\"0.2\"/><path d=\"M200,32H160a16,16,0,0,0-16,16V208a16,16,0,0,0,16,16h40a16,16,0,0,0,16-16V48A16,16,0,0,0,200,32Zm0,176H160V48h40ZM96,32H56A16,16,0,0,0,40,48V208a16,16,0,0,0,16,16H96a16,16,0,0,0,16-16V48A16,16,0,0,0,96,32Zm0,176H56V48H96Z\"/>", "next": "<path d=\"M196.3,134.65,68.19,214.77A8,8,0,0,1,56,208.12V47.88a8,8,0,0,1,12.19-6.65L196.3,121.35A7.83,7.83,0,0,1,196.3,134.65Z\" opacity=\"0.2\"/><path d=\"M200,32a8,8,0,0,0-8,8v69.23L72.43,34.45A15.95,15.95,0,0,0,48,47.88V208.12a16,16,0,0,0,24.43,13.43L192,146.77V216a8,8,0,0,0,16,0V40A8,8,0,0,0,200,32ZM64,207.93V48.05l127.84,80Z\"/>", "prev": "<path d=\"M200,47.88V208.12a8,8,0,0,1-12.19,6.65L59.7,134.65a7.83,7.83,0,0,1,0-13.3L187.81,41.23A8,8,0,0,1,200,47.88Z\" opacity=\"0.2\"/><path d=\"M199.81,34a16,16,0,0,0-16.24.43L64,109.23V40a8,8,0,0,0-16,0V216a8,8,0,0,0,16,0V146.77l119.57,74.78A15.95,15.95,0,0,0,208,208.12V47.88A15.86,15.86,0,0,0,199.81,34ZM192,208,64.16,128,192,48.07Z\"/>", "volup": "<path d=\"M80,88v80H32a8,8,0,0,1-8-8V96a8,8,0,0,1,8-8Z\" opacity=\"0.2\"/><path d=\"M155.51,24.81a8,8,0,0,0-8.42.88L77.25,80H32A16,16,0,0,0,16,96v64a16,16,0,0,0,16,16H77.25l69.84,54.31A8,8,0,0,0,160,224V32A8,8,0,0,0,155.51,24.81ZM32,96H72v64H32ZM144,207.64,88,164.09V91.91l56-43.55Zm54-106.08a40,40,0,0,1,0,52.88,8,8,0,0,1-12-10.58,24,24,0,0,0,0-31.72,8,8,0,0,1,12-10.58ZM248,128a79.9,79.9,0,0,1-20.37,53.34,8,8,0,0,1-11.92-10.67,64,64,0,0,0,0-85.33,8,8,0,1,1,11.92-10.67A79.83,79.83,0,0,1,248,128Z\"/>", "volume": "<path d=\"M80,88v80H32a8,8,0,0,1-8-8V96a8,8,0,0,1,8-8Z\" opacity=\"0.2\"/><path d=\"M155.51,24.81a8,8,0,0,0-8.42.88L77.25,80H32A16,16,0,0,0,16,96v64a16,16,0,0,0,16,16H77.25l69.84,54.31A8,8,0,0,0,160,224V32A8,8,0,0,0,155.51,24.81ZM32,96H72v64H32ZM144,207.64,88,164.09V91.91l56-43.55Zm54-106.08a40,40,0,0,1,0,52.88,8,8,0,0,1-12-10.58,24,24,0,0,0,0-31.72,8,8,0,0,1,12-10.58ZM248,128a79.9,79.9,0,0,1-20.37,53.34,8,8,0,0,1-11.92-10.67,64,64,0,0,0,0-85.33,8,8,0,1,1,11.92-10.67A79.83,79.83,0,0,1,248,128Z\"/>", "voldown": "<path d=\"M80,88v80H32a8,8,0,0,1-8-8V96a8,8,0,0,1,8-8Z\" opacity=\"0.2\"/><path d=\"M155.51,24.81a8,8,0,0,0-8.42.88L77.25,80H32A16,16,0,0,0,16,96v64a16,16,0,0,0,16,16H77.25l69.84,54.31A8,8,0,0,0,160,224V32A8,8,0,0,0,155.51,24.81ZM32,96H72v64H32ZM144,207.64,88,164.09V91.91l56-43.55ZM208,128a39.93,39.93,0,0,1-10,26.46,8,8,0,0,1-12-10.58,24,24,0,0,0,0-31.72,8,8,0,1,1,12-10.58A40,40,0,0,1,208,128Z\"/>", "mute": "<path d=\"M80,88v80H32a8,8,0,0,1-8-8V96a8,8,0,0,1,8-8Z\" opacity=\"0.2\"/><path d=\"M155.51,24.81a8,8,0,0,0-8.42.88L77.25,80H32A16,16,0,0,0,16,96v64a16,16,0,0,0,16,16H77.25l69.84,54.31A8,8,0,0,0,160,224V32A8,8,0,0,0,155.51,24.81ZM32,96H72v64H32ZM144,207.64,88,164.07V91.94l56-43.58Zm101.66-61.3a8,8,0,0,1-11.32,11.32L216,139.31l-18.34,18.35a8,8,0,0,1-11.32-11.32L204.69,128l-18.35-18.34a8,8,0,0,1,11.32-11.32L216,116.69l18.34-18.35a8,8,0,0,1,11.32,11.32L227.31,128Z\"/>", "search": "<path d=\"M192,112a80,80,0,1,1-80-80A80,80,0,0,1,192,112Z\" opacity=\"0.2\"/><path d=\"M229.66,218.34,179.6,168.28a88.21,88.21,0,1,0-11.32,11.31l50.06,50.07a8,8,0,0,0,11.32-11.32ZM40,112a72,72,0,1,1,72,72A72.08,72.08,0,0,1,40,112Z\"/>", "home": "<path d=\"M216,120v96H152V152H104v64H40V120a8,8,0,0,1,2.34-5.66l80-80a8,8,0,0,1,11.32,0l80,80A8,8,0,0,1,216,120Z\" opacity=\"0.2\"/><path d=\"M219.31,108.68l-80-80a16,16,0,0,0-22.62,0l-80,80A15.87,15.87,0,0,0,32,120v96a8,8,0,0,0,8,8h64a8,8,0,0,0,8-8V160h32v56a8,8,0,0,0,8,8h64a8,8,0,0,0,8-8V120A15.87,15.87,0,0,0,219.31,108.68ZM208,208H160V152a8,8,0,0,0-8-8H104a8,8,0,0,0-8,8v56H48V120l80-80,80,80Z\"/>", "grid": "<path d=\"M112,56v48a8,8,0,0,1-8,8H56a8,8,0,0,1-8-8V56a8,8,0,0,1,8-8h48A8,8,0,0,1,112,56Zm88-8H152a8,8,0,0,0-8,8v48a8,8,0,0,0,8,8h48a8,8,0,0,0,8-8V56A8,8,0,0,0,200,48Zm-96,96H56a8,8,0,0,0-8,8v48a8,8,0,0,0,8,8h48a8,8,0,0,0,8-8V152A8,8,0,0,0,104,144Zm96,0H152a8,8,0,0,0-8,8v48a8,8,0,0,0,8,8h48a8,8,0,0,0,8-8V152A8,8,0,0,0,200,144Z\" opacity=\"0.2\"/><path d=\"M200,136H152a16,16,0,0,0-16,16v48a16,16,0,0,0,16,16h48a16,16,0,0,0,16-16V152A16,16,0,0,0,200,136Zm0,64H152V152h48v48ZM104,40H56A16,16,0,0,0,40,56v48a16,16,0,0,0,16,16h48a16,16,0,0,0,16-16V56A16,16,0,0,0,104,40Zm0,64H56V56h48v48Zm96-64H152a16,16,0,0,0-16,16v48a16,16,0,0,0,16,16h48a16,16,0,0,0,16-16V56A16,16,0,0,0,200,40Zm0,64H152V56h48v48Zm-96,32H56a16,16,0,0,0-16,16v48a16,16,0,0,0,16,16h48a16,16,0,0,0,16-16V152A16,16,0,0,0,104,136Zm0,64H56V152h48v48Z\"/>", "apps": "<path d=\"M112,56v48a8,8,0,0,1-8,8H56a8,8,0,0,1-8-8V56a8,8,0,0,1,8-8h48A8,8,0,0,1,112,56Zm88-8H152a8,8,0,0,0-8,8v48a8,8,0,0,0,8,8h48a8,8,0,0,0,8-8V56A8,8,0,0,0,200,48Zm-96,96H56a8,8,0,0,0-8,8v48a8,8,0,0,0,8,8h48a8,8,0,0,0,8-8V152A8,8,0,0,0,104,144Zm96,0H152a8,8,0,0,0-8,8v48a8,8,0,0,0,8,8h48a8,8,0,0,0,8-8V152A8,8,0,0,0,200,144Z\" opacity=\"0.2\"/><path d=\"M200,136H152a16,16,0,0,0-16,16v48a16,16,0,0,0,16,16h48a16,16,0,0,0,16-16V152A16,16,0,0,0,200,136Zm0,64H152V152h48v48ZM104,40H56A16,16,0,0,0,40,56v48a16,16,0,0,0,16,16h48a16,16,0,0,0,16-16V56A16,16,0,0,0,104,40Zm0,64H56V56h48v48Zm96-64H152a16,16,0,0,0-16,16v48a16,16,0,0,0,16,16h48a16,16,0,0,0,16-16V56A16,16,0,0,0,200,40Zm0,64H152V56h48v48Zm-96,32H56a16,16,0,0,0-16,16v48a16,16,0,0,0,16,16h48a16,16,0,0,0,16-16V152A16,16,0,0,0,104,136Zm0,64H56V152h48v48Z\"/>", "catalog": "<path d=\"M112,56v48a8,8,0,0,1-8,8H56a8,8,0,0,1-8-8V56a8,8,0,0,1,8-8h48A8,8,0,0,1,112,56Zm88-8H152a8,8,0,0,0-8,8v48a8,8,0,0,0,8,8h48a8,8,0,0,0,8-8V56A8,8,0,0,0,200,48Zm-96,96H56a8,8,0,0,0-8,8v48a8,8,0,0,0,8,8h48a8,8,0,0,0,8-8V152A8,8,0,0,0,104,144Zm96,0H152a8,8,0,0,0-8,8v48a8,8,0,0,0,8,8h48a8,8,0,0,0,8-8V152A8,8,0,0,0,200,144Z\" opacity=\"0.2\"/><path d=\"M200,136H152a16,16,0,0,0-16,16v48a16,16,0,0,0,16,16h48a16,16,0,0,0,16-16V152A16,16,0,0,0,200,136Zm0,64H152V152h48v48ZM104,40H56A16,16,0,0,0,40,56v48a16,16,0,0,0,16,16h48a16,16,0,0,0,16-16V56A16,16,0,0,0,104,40Zm0,64H56V56h48v48Zm96-64H152a16,16,0,0,0-16,16v48a16,16,0,0,0,16,16h48a16,16,0,0,0,16-16V56A16,16,0,0,0,200,40Zm0,64H152V56h48v48Zm-96,32H56a16,16,0,0,0-16,16v48a16,16,0,0,0,16,16h48a16,16,0,0,0,16-16V152A16,16,0,0,0,104,136Zm0,64H56V152h48v48Z\"/>", "sliders": "<path d=\"M128,80a24,24,0,1,1-24-24A24,24,0,0,1,128,80Zm40,72a24,24,0,1,0,24,24A24,24,0,0,0,168,152Z\" opacity=\"0.2\"/><path d=\"M40,88H73a32,32,0,0,0,62,0h81a8,8,0,0,0,0-16H135a32,32,0,0,0-62,0H40a8,8,0,0,0,0,16Zm64-24A16,16,0,1,1,88,80,16,16,0,0,1,104,64ZM216,168H199a32,32,0,0,0-62,0H40a8,8,0,0,0,0,16h97a32,32,0,0,0,62,0h17a8,8,0,0,0,0-16Zm-48,24a16,16,0,1,1,16-16A16,16,0,0,1,168,192Z\"/>", "settings": "<path d=\"M128,80a24,24,0,1,1-24-24A24,24,0,0,1,128,80Zm40,72a24,24,0,1,0,24,24A24,24,0,0,0,168,152Z\" opacity=\"0.2\"/><path d=\"M40,88H73a32,32,0,0,0,62,0h81a8,8,0,0,0,0-16H135a32,32,0,0,0-62,0H40a8,8,0,0,0,0,16Zm64-24A16,16,0,1,1,88,80,16,16,0,0,1,104,64ZM216,168H199a32,32,0,0,0-62,0H40a8,8,0,0,0,0,16h97a32,32,0,0,0,62,0h17a8,8,0,0,0,0-16Zm-48,24a16,16,0,1,1,16-16A16,16,0,0,1,168,192Z\"/>", "mic": "<path d=\"M168,64v64a40,40,0,0,1-40,40h0a40,40,0,0,1-40-40V64a40,40,0,0,1,40-40h0A40,40,0,0,1,168,64Z\" opacity=\"0.2\"/><path d=\"M128,176a48.05,48.05,0,0,0,48-48V64a48,48,0,0,0-96,0v64A48.05,48.05,0,0,0,128,176ZM96,64a32,32,0,0,1,64,0v64a32,32,0,0,1-64,0Zm40,143.6V240a8,8,0,0,1-16,0V207.6A80.11,80.11,0,0,1,48,128a8,8,0,0,1,16,0,64,64,0,0,0,128,0,8,8,0,0,1,16,0A80.11,80.11,0,0,1,136,207.6Z\"/>", "voice": "<path d=\"M168,64v64a40,40,0,0,1-40,40h0a40,40,0,0,1-40-40V64a40,40,0,0,1,40-40h0A40,40,0,0,1,168,64Z\" opacity=\"0.2\"/><path d=\"M128,176a48.05,48.05,0,0,0,48-48V64a48,48,0,0,0-96,0v64A48.05,48.05,0,0,0,128,176ZM96,64a32,32,0,0,1,64,0v64a32,32,0,0,1-64,0Zm40,143.6V240a8,8,0,0,1-16,0V207.6A80.11,80.11,0,0,1,48,128a8,8,0,0,1,16,0,64,64,0,0,0,128,0,8,8,0,0,1,16,0A80.11,80.11,0,0,1,136,207.6Z\"/>", "wifi": "<path d=\"M238.2,87.69l-104,125.43a8,8,0,0,1-12.3,0L17.8,87.69a7.79,7.79,0,0,1,1.31-11.21,180.75,180.75,0,0,1,217.78,0A7.79,7.79,0,0,1,238.2,87.69Z\" opacity=\"0.2\"/><path d=\"M247.89,80.91a15.93,15.93,0,0,0-6.17-10.81A186.67,186.67,0,0,0,128,32,186.67,186.67,0,0,0,14.28,70.1,15.93,15.93,0,0,0,8.11,80.91,15.65,15.65,0,0,0,11.65,92.8l104,125.43A15.93,15.93,0,0,0,128,224h0a15.93,15.93,0,0,0,12.31-5.77l104-125.43A15.65,15.65,0,0,0,247.89,80.91ZM128,208,24.09,82.74A170.76,170.76,0,0,1,128,48,170.76,170.76,0,0,1,231.91,82.74Z\"/>", "lock": "<path d=\"M216,96V208a8,8,0,0,1-8,8H48a8,8,0,0,1-8-8V96a8,8,0,0,1,8-8H208A8,8,0,0,1,216,96Z\" opacity=\"0.2\"/><path d=\"M208,80H176V56a48,48,0,0,0-96,0V80H48A16,16,0,0,0,32,96V208a16,16,0,0,0,16,16H208a16,16,0,0,0,16-16V96A16,16,0,0,0,208,80ZM96,56a32,32,0,0,1,64,0V80H96ZM208,208H48V96H208V208Zm-68-56a12,12,0,1,1-12-12A12,12,0,0,1,140,152Z\"/>", "clipboard": "<path d=\"M208,48V216a8,8,0,0,1-8,8H56a8,8,0,0,1-8-8V48a8,8,0,0,1,8-8H96a39.83,39.83,0,0,0-8,24v8h80V64a39.83,39.83,0,0,0-8-24h40A8,8,0,0,1,208,48Z\" opacity=\"0.2\"/><path d=\"M200,32H163.74a47.92,47.92,0,0,0-71.48,0H56A16,16,0,0,0,40,48V216a16,16,0,0,0,16,16H200a16,16,0,0,0,16-16V48A16,16,0,0,0,200,32Zm-72,0a32,32,0,0,1,32,32H96A32,32,0,0,1,128,32Zm72,184H56V48H82.75A47.93,47.93,0,0,0,80,64v8a8,8,0,0,0,8,8h80a8,8,0,0,0,8-8V64a47.93,47.93,0,0,0-2.75-16H200Z\"/>", "command": "<path d=\"M224,56V200a8,8,0,0,1-8,8H40a8,8,0,0,1-8-8V56a8,8,0,0,1,8-8H216A8,8,0,0,1,224,56Z\" opacity=\"0.2\"/><path d=\"M128,128a8,8,0,0,1-3,6.25l-40,32a8,8,0,1,1-10-12.5L107.19,128,75,102.25a8,8,0,1,1,10-12.5l40,32A8,8,0,0,1,128,128Zm48,24H136a8,8,0,0,0,0,16h40a8,8,0,0,0,0-16Zm56-96V200a16,16,0,0,1-16,16H40a16,16,0,0,1-16-16V56A16,16,0,0,1,40,40H216A16,16,0,0,1,232,56ZM216,200V56H40V200H216Z\"/>", "terminal": "<path d=\"M224,56V200a8,8,0,0,1-8,8H40a8,8,0,0,1-8-8V56a8,8,0,0,1,8-8H216A8,8,0,0,1,224,56Z\" opacity=\"0.2\"/><path d=\"M128,128a8,8,0,0,1-3,6.25l-40,32a8,8,0,1,1-10-12.5L107.19,128,75,102.25a8,8,0,1,1,10-12.5l40,32A8,8,0,0,1,128,128Zm48,24H136a8,8,0,0,0,0,16h40a8,8,0,0,0,0-16Zm56-96V200a16,16,0,0,1-16,16H40a16,16,0,0,1-16-16V56A16,16,0,0,1,40,40H216A16,16,0,0,1,232,56ZM216,200V56H40V200H216Z\"/>", "star": "<path d=\"M229.06,108.79l-48.7,42,14.88,62.79a8.4,8.4,0,0,1-12.52,9.17L128,189.09,73.28,222.74a8.4,8.4,0,0,1-12.52-9.17l14.88-62.79-48.7-42A8.46,8.46,0,0,1,31.73,94L95.64,88.8l24.62-59.6a8.36,8.36,0,0,1,15.48,0l24.62,59.6L224.27,94A8.46,8.46,0,0,1,229.06,108.79Z\" opacity=\"0.2\"/><path d=\"M239.18,97.26A16.38,16.38,0,0,0,224.92,86l-59-4.76L143.14,26.15a16.36,16.36,0,0,0-30.27,0L90.11,81.23,31.08,86a16.46,16.46,0,0,0-9.37,28.86l45,38.83L53,211.75a16.38,16.38,0,0,0,24.5,17.82L128,198.49l50.53,31.08A16.4,16.4,0,0,0,203,211.75l-13.76-58.07,45-38.83A16.43,16.43,0,0,0,239.18,97.26Zm-15.34,5.47-48.7,42a8,8,0,0,0-2.56,7.91l14.88,62.8a.37.37,0,0,1-.17.48c-.18.14-.23.11-.38,0l-54.72-33.65a8,8,0,0,0-8.38,0L69.09,215.94c-.15.09-.19.12-.38,0a.37.37,0,0,1-.17-.48l14.88-62.8a8,8,0,0,0-2.56-7.91l-48.7-42c-.12-.1-.23-.19-.13-.5s.18-.27.33-.29l63.92-5.16A8,8,0,0,0,103,91.86l24.62-59.61c.08-.17.11-.25.35-.25s.27.08.35.25L153,91.86a8,8,0,0,0,6.75,4.92l63.92,5.16c.15,0,.24,0,.33.29S224,102.63,223.84,102.73Z\"/>", "favorite": "<path d=\"M229.06,108.79l-48.7,42,14.88,62.79a8.4,8.4,0,0,1-12.52,9.17L128,189.09,73.28,222.74a8.4,8.4,0,0,1-12.52-9.17l14.88-62.79-48.7-42A8.46,8.46,0,0,1,31.73,94L95.64,88.8l24.62-59.6a8.36,8.36,0,0,1,15.48,0l24.62,59.6L224.27,94A8.46,8.46,0,0,1,229.06,108.79Z\" opacity=\"0.2\"/><path d=\"M239.18,97.26A16.38,16.38,0,0,0,224.92,86l-59-4.76L143.14,26.15a16.36,16.36,0,0,0-30.27,0L90.11,81.23,31.08,86a16.46,16.46,0,0,0-9.37,28.86l45,38.83L53,211.75a16.38,16.38,0,0,0,24.5,17.82L128,198.49l50.53,31.08A16.4,16.4,0,0,0,203,211.75l-13.76-58.07,45-38.83A16.43,16.43,0,0,0,239.18,97.26Zm-15.34,5.47-48.7,42a8,8,0,0,0-2.56,7.91l14.88,62.8a.37.37,0,0,1-.17.48c-.18.14-.23.11-.38,0l-54.72-33.65a8,8,0,0,0-8.38,0L69.09,215.94c-.15.09-.19.12-.38,0a.37.37,0,0,1-.17-.48l14.88-62.8a8,8,0,0,0-2.56-7.91l-48.7-42c-.12-.1-.23-.19-.13-.5s.18-.27.33-.29l63.92-5.16A8,8,0,0,0,103,91.86l24.62-59.61c.08-.17.11-.25.35-.25s.27.08.35.25L153,91.86a8,8,0,0,0,6.75,4.92l63.92,5.16c.15,0,.24,0,.33.29S224,102.63,223.84,102.73Z\"/>", "expand": "<path d=\"M208,48V208H48V48Z\" opacity=\"0.2\"/><path d=\"M216,48V96a8,8,0,0,1-16,0V67.31l-42.34,42.35a8,8,0,0,1-11.32-11.32L188.69,56H160a8,8,0,0,1,0-16h48A8,8,0,0,1,216,48ZM98.34,146.34,56,188.69V160a8,8,0,0,0-16,0v48a8,8,0,0,0,8,8H96a8,8,0,0,0,0-16H67.31l42.35-42.34a8,8,0,0,0-11.32-11.32ZM208,152a8,8,0,0,0-8,8v28.69l-42.34-42.35a8,8,0,0,0-11.32,11.32L188.69,200H160a8,8,0,0,0,0,16h48a8,8,0,0,0,8-8V160A8,8,0,0,0,208,152ZM67.31,56H96a8,8,0,0,0,0-16H48a8,8,0,0,0-8,8V96a8,8,0,0,0,16,0V67.31l42.34,42.35a8,8,0,0,0,11.32-11.32Z\"/>", "fullscreen": "<path d=\"M208,48V208H48V48Z\" opacity=\"0.2\"/><path d=\"M216,48V96a8,8,0,0,1-16,0V67.31l-42.34,42.35a8,8,0,0,1-11.32-11.32L188.69,56H160a8,8,0,0,1,0-16h48A8,8,0,0,1,216,48ZM98.34,146.34,56,188.69V160a8,8,0,0,0-16,0v48a8,8,0,0,0,8,8H96a8,8,0,0,0,0-16H67.31l42.35-42.34a8,8,0,0,0-11.32-11.32ZM208,152a8,8,0,0,0-8,8v28.69l-42.34-42.35a8,8,0,0,0-11.32,11.32L188.69,200H160a8,8,0,0,0,0,16h48a8,8,0,0,0,8-8V160A8,8,0,0,0,208,152ZM67.31,56H96a8,8,0,0,0,0-16H48a8,8,0,0,0-8,8V96a8,8,0,0,0,16,0V67.31l42.34,42.35a8,8,0,0,0,11.32-11.32Z\"/>", "back": "<path d=\"M160,48V208L80,128Z\" opacity=\"0.2\"/><path d=\"M163.06,40.61a8,8,0,0,0-8.72,1.73l-80,80a8,8,0,0,0,0,11.32l80,80A8,8,0,0,0,168,208V48A8,8,0,0,0,163.06,40.61ZM152,188.69,91.31,128,152,67.31Z\"/>", "chevron": "<path d=\"M176,128,96,208V48Z\" opacity=\"0.2\"/><path d=\"M181.66,122.34l-80-80A8,8,0,0,0,88,48V208a8,8,0,0,0,13.66,5.66l80-80A8,8,0,0,0,181.66,122.34ZM104,188.69V67.31L164.69,128Z\"/>"};
const TRAZOS = {
  play: '<path d="M8 5.2v13.6L19 12z"/>',
  pause: '<path d="M8 5v14M16 5v14"/>',
  stop: '<rect x="6" y="6" width="12" height="12" rx="2"/>',
  next: '<path d="M6 5.5 14 12l-8 6.5zM17.5 5v14"/>',
  prev: '<path d="M18 5.5 10 12l8 6.5zM6.5 5v14"/>',
  forward: '<path d="m5 5 7 7-7 7M12.5 5l7 7-7 7"/>',
  back: '<path d="m19 5-7 7 7 7M11.5 5l-7 7 7 7"/>',
  expand: '<path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5"/>',
  shrink: '<path d="M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5"/>',
  "fullscreen-exit": '<path d="M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5"/>',
  volume: '<path d="M4 9.5v5h3.5L13 19V5L7.5 9.5H4zM16 9a4.2 4.2 0 0 1 0 6M18.5 6.5a8 8 0 0 1 0 11"/>',
  "volume-down": '<path d="M4 9.5v5h3.5L13 19V5L7.5 9.5H4zM16 10a3 3 0 0 1 0 4"/>',
  mute: '<path d="M4 9.5v5h3.5L13 19V5L7.5 9.5H4zM16 9.5l5 5M21 9.5l-5 5"/>',
  subtitle: '<rect x="3" y="6" width="18" height="12" rx="2.5"/><path d="M7 11h5M7 14.5h8M15 11h2"/>',
  speed: '<path d="M4 15a8 8 0 1 1 16 0"/><path d="M12 15 16.5 8"/><circle cx="12" cy="15" r="1.4"/>',
  repeat: '<path d="M17 3.5 20.5 7 17 10.5M20.5 7H7a3 3 0 0 0-3 3v1M7 20.5 3.5 17 7 13.5M3.5 17H17a3 3 0 0 0 3-3v-1"/>',
  shuffle: '<path d="M4 6h4l8 12h4M20 6h-4l-2.4 3.6M4 18h4l2.4-3.6M17 3.5 20.5 6 17 8.5M17 15.5l3.5 2.5L17 20.5"/>',
  list: '<path d="M9 6h11M9 12h11M9 18h11M4.5 6h.1M4.5 12h.1M4.5 18h.1"/>',
  playlist: '<path d="M4 6h13M4 11h13M4 16h7M16 14v7l6-3.5z"/>',
  search: '<circle cx="10.5" cy="10.5" r="6.5"/><path d="m15.5 15.5 5 5"/>',
  home: '<path d="m4 11 8-7 8 7M6.5 9.5V20h11V9.5"/>',
  settings: '<circle cx="12" cy="12" r="3.2"/><path d="M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M18.4 5.6l-2.1 2.1M7.7 16.3l-2.1 2.1"/>',
  power: '<path d="M12 3v8M6.3 6.5a8 8 0 1 0 11.4 0"/>',
  lock: '<rect x="5" y="10.5" width="14" height="9.5" rx="2.5"/><path d="M8 10.5V8a4 4 0 0 1 8 0v2.5M12 14.5v2"/>',
  moon: '<path d="M20 14.5A8.5 8.5 0 1 1 9.5 4a7 7 0 0 0 10.5 10.5z"/>',
  restart: '<path d="M20 12a8 8 0 1 1-2.3-5.6M20 3.5V8h-4.5"/>',
  logout: '<path d="M14 4h4a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-4M10 8l-4 4 4 4M6 12h10"/>',
  monitor: '<rect x="3" y="4.5" width="18" height="12" rx="2"/><path d="M9 20.5h6M12 16.5v4"/>',
  keyboard: '<rect x="3" y="6.5" width="18" height="11" rx="2.5"/><path d="M7 10h.1M11 10h.1M15 10h.1M7 13.5h.1M17 13.5h.1M10 13.5h4"/>',
  mouse: '<rect x="7" y="3.5" width="10" height="17" rx="5"/><path d="M12 7v3.5"/>',
  scroll: '<rect x="7" y="3.5" width="10" height="17" rx="5"/><path d="m9.5 9 2.5-2.5L14.5 9M9.5 15l2.5 2.5L14.5 15"/>',
  text: '<path d="M5 6V4.5h14V6M12 4.5V20M9 20h6"/>',
  folder: '<path d="M3.5 7a2 2 0 0 1 2-2h4l2.5 3h6.5a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2z"/>',
  file: '<path d="M7 3.5h7l4 4v13H7zM14 3.5v4h4"/>',
  task: '<rect x="4" y="4" width="16" height="16" rx="3"/><path d="m8.5 12.5 2.5 2.5 4.5-5"/>',
  terminal: '<rect x="3.5" y="5" width="17" height="14" rx="2.5"/><path d="m7 9.5 3 2.5-3 2.5M12.5 15H17"/>',
  chart: '<path d="M4 20V10M10 20V4M16 20v-8M21 20H3"/>',
  window: '<rect x="4" y="5" width="16" height="14" rx="2.5"/><path d="M4 9.5h16M7 7.3h.1M10 7.3h.1"/>',
  launch: '<path d="M12 15c4-1.5 6.5-6 7-11-5 .5-9.5 3-11 7l-3.5 1L6 13.5 4.5 15l1.5 1.5L7.5 13l3 1.5z"/><circle cx="14" cy="10" r="1.8"/>',
  magnifier: '<circle cx="10.5" cy="10.5" r="6.5"/><path d="m15.5 15.5 5 5M10.5 8v5M8 10.5h5"/>',
  disc: '<circle cx="12" cy="12" r="8.5"/><circle cx="12" cy="12" r="2.6"/>',
  clipboard: '<rect x="6" y="5" width="12" height="15.5" rx="2.5"/><path d="M9.5 5a2.5 2.5 0 0 1 5 0M9.5 11h5M9.5 15h5"/>',
  copy: '<rect x="9" y="9" width="11" height="11" rx="2.5"/><path d="M5 15H4.5A1.5 1.5 0 0 1 3 13.5v-9A1.5 1.5 0 0 1 4.5 3h9A1.5 1.5 0 0 1 15 4.5V5"/>',
  paste: '<rect x="6" y="5" width="12" height="15.5" rx="2.5"/><path d="M9.5 5a2.5 2.5 0 0 1 5 0M12 10v6M9.5 13.5 12 16l2.5-2.5"/>',
  cut: '<circle cx="7" cy="7" r="3"/><circle cx="7" cy="17" r="3"/><path d="M9.5 9.5 20 19M9.5 14.5 20 5"/>',
  camera: '<path d="M4 8h3l2-2.5h6L17 8h3a1.5 1.5 0 0 1 1.5 1.5V18A1.5 1.5 0 0 1 20 19.5H4A1.5 1.5 0 0 1 2.5 18V9.5A1.5 1.5 0 0 1 4 8z"/><circle cx="12" cy="13.5" r="3.4"/>',
  image: '<rect x="3.5" y="5" width="17" height="14" rx="2.5"/><circle cx="9" cy="10" r="1.8"/><path d="m5 18 5-5 3 3 3-3 3 3"/>',
  music: '<path d="M9 18.5V6l10-2v12.5"/><circle cx="6.5" cy="18.5" r="2.8"/><circle cx="16.5" cy="16.5" r="2.8"/>',
  video: '<rect x="3" y="6" width="13" height="12" rx="2.5"/><path d="m16 10.5 5-3v9l-5-3"/>',
  "video-cam": '<rect x="3" y="6" width="13" height="12" rx="2.5"/><path d="m16 10.5 5-3v9l-5-3"/>',
  "video-off": '<path d="M4 4l16 16M10 6h6a2 2 0 0 1 2 2v2.5l3-2v9l-3-2V18a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h1"/>',
  browser: '<circle cx="12" cy="12" r="8.5"/><path d="M3.5 12h17M12 3.5a13 13 0 0 1 0 17M12 3.5a13 13 0 0 0 0 17"/>',
  tab: '<rect x="3.5" y="6" width="17" height="13" rx="2.5"/><path d="M3.5 9.5h17M7 9.5V6h6v3.5"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  minus: '<path d="M5 12h14"/>',
  close: '<path d="m6 6 12 12M18 6 6 18"/>',
  check: '<path d="m4.5 12.5 5 5 10-11"/>',
  "arrow-up": '<path d="M12 19V5M6 11l6-6 6 6"/>',
  "arrow-down": '<path d="M12 5v14M6 13l6 6 6-6"/>',
  "arrow-left": '<path d="M19 12H5M11 6l-6 6 6 6"/>',
  "arrow-right": '<path d="M5 12h14M13 6l6 6-6 6"/>',
  enter: '<path d="M20 5v6a3 3 0 0 1-3 3H6M10 10l-4 4 4 4"/>',
  mic: '<rect x="9" y="3.5" width="6" height="11" rx="3"/><path d="M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21"/>',
  "mic-off": '<path d="M4 4l16 16M9 6.5A3 3 0 0 1 15 6v5M9 11v1a3 3 0 0 0 5 2.2M5.5 11a6.5 6.5 0 0 0 10.4 5.2M12 17.5V21"/>',
  hand: '<path d="M8 12V6a1.8 1.8 0 0 1 3.6 0V5a1.8 1.8 0 0 1 3.6 0v1a1.8 1.8 0 0 1 3.4 1v6.5c0 4-2.6 7-6.3 7S6 17.6 4.9 14.6L3.4 10.4c-.4-1.2 1.1-2.1 2.1-1.3L8 11z"/>',
  chat: '<path d="M4 5.5h16v11H9l-5 4z"/><path d="M8 10h8M8 13h5"/>',
  share: '<path d="M12 15V4M8 7.5 12 3.5l4 4M5 13v6.5h14V13"/>',
  heart: '<path d="M12 20s-7.5-4.6-9.3-9A5.2 5.2 0 0 1 12 6.4 5.2 5.2 0 0 1 21.3 11C19.5 15.4 12 20 12 20z"/>',
  star: '<path d="m12 3.5 2.6 5.3 5.9.9-4.3 4.1 1 5.8-5.2-2.7-5.2 2.7 1-5.8L3.5 9.7l5.9-.9z"/>',
  game: '<path d="M7 8h10a5 5 0 0 1 5 5c0 2.8-2.2 5-5 5-1.4 0-2.6-.6-3.5-1.5h-3C9.6 17.4 8.4 18 7 18a5 5 0 0 1-5-5 5 5 0 0 1 5-5z"/><path d="M8 11v4M6 13h4M16.5 11h.1M18.5 14h.1"/>',
  cube: '<path d="m12 3.5 8 4.5v8l-8 4.5-8-4.5V8zM12 12l8-4M12 12 4 8M12 12v8.5"/>',
  presentation: '<rect x="3.5" y="4" width="17" height="12" rx="2"/><path d="M12 16v3M8 21l4-2 4 2M8 12.5 11 9l2.5 2L16 8"/>',
  slide: '<rect x="4" y="5" width="16" height="11" rx="2"/><path d="M8 20h8M12 16v4"/>',
  "zoom-in": '<circle cx="10.5" cy="10.5" r="6.5"/><path d="m15.5 15.5 5 5M10.5 8v5M8 10.5h5"/>',
  "zoom-out": '<circle cx="10.5" cy="10.5" r="6.5"/><path d="m15.5 15.5 5 5M8 10.5h5"/>',
  info: '<circle cx="12" cy="12" r="8.5"/><path d="M12 11v5M12 8h.1"/>',
  clock: '<circle cx="12" cy="12" r="8.5"/><path d="M12 7.5V12l3 2"/>',
  download: '<path d="M12 4v11M7.5 11 12 15.5 16.5 11M5 19.5h14"/>',
  upload: '<path d="M12 15V4M7.5 8 12 3.5 16.5 8M5 19.5h14"/>',
  trash: '<path d="M4.5 6.5h15M9.5 6V4h5v2M6.5 6.5l1 13h9l1-13M10 10.5v6M14 10.5v6"/>',
  refresh: '<path d="M20 12a8 8 0 1 1-2.3-5.6M20 3.5V8h-4.5"/>',
  bookmark: '<path d="M7 4h10v16l-5-3.5L7 20z"/>',
  history: '<path d="M4 12a8 8 0 1 1 2.3 5.6M4 20v-4.5h4.5M12 8v4.5l3 2"/>',
  print: '<path d="M7 8V4h10v4M7 16H4.5v-6h15v6H17M7 13.5h10V20H7z"/>',
  save: '<path d="M5 4h11l3 3v13H5zM8 4v5h7V4M8 20v-6h8v6"/>',
  open: '<path d="M12 4v11M8 11l4 4 4-4M5 19.5h14"/>',
  aspect: '<rect x="3.5" y="7" width="17" height="10" rx="2"/><path d="M7 12h10"/>',
  audio: '<path d="M4 10v4M8 7v10M12 4.5v15M16 7v10M20 10v4"/>',
  radio: '<circle cx="12" cy="13" r="2.2"/><path d="M7.5 8.5a6.4 6.4 0 0 0 0 9M16.5 8.5a6.4 6.4 0 0 1 0 9M5 6a10 10 0 0 0 0 14M19 6a10 10 0 0 1 0 14"/>',
  tv: '<rect x="3" y="7" width="18" height="12" rx="2.5"/><path d="m8 3.5 4 3.5 4-3.5"/>',
  film: '<rect x="4" y="4" width="16" height="16" rx="2.5"/><path d="M8 4v16M16 4v16M4 9h4M4 15h4M16 9h4M16 15h4"/>',
  grid: '<rect x="4" y="4" width="7" height="7" rx="1.8"/><rect x="13" y="4" width="7" height="7" rx="1.8"/><rect x="4" y="13" width="7" height="7" rx="1.8"/><rect x="13" y="13" width="7" height="7" rx="1.8"/>',
  dots: '<circle cx="5" cy="12" r="1.6"/><circle cx="12" cy="12" r="1.6"/><circle cx="19" cy="12" r="1.6"/>',
  sun: '<circle cx="12" cy="12" r="4"/><path d="M12 3v2.5M12 18.5V21M3 12h2.5M18.5 12H21M5.6 5.6l1.8 1.8M16.6 16.6l1.8 1.8M18.4 5.6l-1.8 1.8M7.4 16.6l-1.8 1.8"/>',
  contrast: '<circle cx="12" cy="12" r="8.5"/><path d="M12 3.5a8.5 8.5 0 0 1 0 17z" fill="currentColor" stroke="none"/>',
  crop: '<path d="M7 3.5V16a1.5 1.5 0 0 0 1.5 1.5H20M4 7.5h12.5A1.5 1.5 0 0 1 18 9v11.5"/>',
  rotate: '<path d="M20 12a8 8 0 1 1-2.3-5.6M20 3.5V8h-4.5"/>',
  jump: '<path d="m6 5 7 7-7 7M13.5 5l7 7-7 7"/>',
  chapter: '<path d="M6 5v14M10 5.5 18 12l-8 6.5z"/>',
  pip: '<rect x="3.5" y="5" width="17" height="14" rx="2.5"/><rect x="12" y="12" width="6" height="4.5" rx="1"/>',
  cast: '<path d="M4 17.5a3 3 0 0 1 3 3M4 13.5a7 7 0 0 1 7 7M4 9.5a11 11 0 0 1 11 11"/><path d="M14 5h4.5A1.5 1.5 0 0 1 20 6.5v11A1.5 1.5 0 0 1 18.5 19H14"/>',
  like: '<path d="M7 20.5v-9M7 11.5 11.5 4c1.8 0 3 1.2 3 3l-.7 3.5H19a2 2 0 0 1 2 2.4l-1.2 5.6a2 2 0 0 1-2 1.5H7"/>',
  dislike: '<path d="M17 3.5v9M17 12.5 12.5 20c-1.8 0-3-1.2-3-3l.7-3.5H5a2 2 0 0 1-2-2.4L4.2 5.5A2 2 0 0 1 6.2 4H17"/>',
  bell: '<path d="M6 16.5v-5a6 6 0 0 1 12 0v5l1.5 3h-15zM10 20a2.2 2.2 0 0 0 4 0"/>',
  user: '<circle cx="12" cy="8" r="3.8"/><path d="M5 20.5a7 7 0 0 1 14 0"/>',
  globe: '<circle cx="12" cy="12" r="8.5"/><path d="M3.5 12h17M12 3.5a13 13 0 0 1 0 17M12 3.5a13 13 0 0 0 0 17"/>',
  link: '<path d="M10 14a4.5 4.5 0 0 0 6.4 0l3-3a4.5 4.5 0 1 0-6.4-6.4l-1.5 1.5M14 10a4.5 4.5 0 0 0-6.4 0l-3 3a4.5 4.5 0 1 0 6.4 6.4l1.5-1.5"/>',
  key: '<circle cx="8" cy="15" r="4.5"/><path d="m11.5 11.5 8-8M16.5 6.5l3 3M14 9l2.5 2.5"/>',
  number: '<path d="M9.5 4 8 20M16.5 4 15 20M4.5 9h16M4 15h16"/>'
};
function icono(nombre) {
  if (FOSFORO[nombre]) {
    return '<svg class="icono" viewBox="0 0 256 256" fill="currentColor" aria-hidden="true">' + FOSFORO[nombre] + "</svg>";
  }
  const trazo = TRAZOS[nombre] || TRAZOS.dots;
  const clase = nombre === "play" ? "icono icono-play"
    : (nombre === "forward" || nombre === "next" ? "icono icono-chevron" : "icono");
  return '<svg class="' + clase + '" viewBox="0 0 24 24" fill="none" ' +
    'stroke="currentColor" stroke-width="2.8" stroke-linecap="round" ' +
    'stroke-linejoin="round" aria-hidden="true">' + trazo + "</svg>";
}

/* ---------- Estado y conexión ---------- */
const $ = (s) => document.querySelector(s);
const esArchivo = location.protocol === "file:";
let ws = null, siguienteId = 1, conectado = false, autenticado = false;
let catalogo = [], categoriaActiva = "Todas", modificadores = new Set();
const pendientes = new Map();

function estado(texto, clase) {
  const el = $("#estado");
  el.textContent = texto;
  el.className = "estado " + clase;
}
let toastTimer = 0;
function toast(texto) {
  const el = $("#toast");
  el.textContent = texto;
  el.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { el.hidden = true; }, 2600);
}

function enviar(mensaje) {
  if (!ws || ws.readyState !== WebSocket.OPEN) return null;
  mensaje.id = siguienteId++;
  ws.send(JSON.stringify(mensaje));
  return mensaje.id;
}
function accion(nombre, params) {
  if (!autenticado) { toast("Primero empareja con tu PC."); return Promise.resolve(null); }
  return new Promise((resolve) => {
    const id = enviar({ type: "action", action: nombre, params: params || {} });
    if (id === null) { resolve(null); return; }
    pendientes.set(id, resolve);
    setTimeout(() => { if (pendientes.delete(id)) resolve(null); }, 8000);
  });
}

function conectar() {
  if (esArchivo) {
    estado("Sin servidor (maqueta)", "desconectado");
    $("#pair-error").textContent =
      "Estás abriendo el archivo suelto: no hay servidor al que conectarse. " +
      "Abre esta página desde la PC, en el puerto 19513.";
    return;
  }
  estado("Conectando…", "conectando");
  const proto = location.protocol === "https:" ? "wss://" : "ws://";
  ws = new WebSocket(proto + location.host + "/ws");
  ws.onopen = () => {
    conectado = true;
    const token = sessionStorage.getItem("nexa-token");
    if (token) {
      enviar({ type: "hello", token,
               device: sessionStorage.getItem("nexa-device") || "Navegador web" });
      estado("Verificando sesión…", "conectando");
    } else {
      estado("Esperando código", "conectando");
      mostrarVista("pair");
    }
  };
  ws.onmessage = (ev) => {
    let m;
    try { m = JSON.parse(ev.data); } catch { return; }
    if (m.type === "frame") { pintarFrame(m); return; }
    if (m.type === "pair_ok" || m.type === "hello_ok") { sesionOk(m); return; }
    if (m.type === "error") {
      $("#pair-error").textContent = m.message || "El servidor rechazó la conexión.";
      if (m.code === "bad_token") sessionStorage.removeItem("nexa-token");
      autenticado = false;
      estado("Sin sesión", "desconectado");
      mostrarVista("pair");
      return;
    }
    if (m.type === "result") {
      const resolve = pendientes.get(m.id);
      if (resolve) { pendientes.delete(m.id); resolve(m); }
      if (!m.ok && m.error) toast(m.error);
    }
  };
  ws.onclose = () => {
    conectado = false; autenticado = false;
    estado("Desconectado", "desconectado");
    $("#servidor-nombre").textContent = "Sin conexión";
    pararPantallaLocal();
  };
  ws.onerror = () => { estado("Error de conexión", "desconectado"); };
}

async function sesionOk(m) {
  autenticado = true;
  if (m.token) sessionStorage.setItem("nexa-token", m.token);
  estado("Conectado", "conectado");
  $("#servidor-nombre").textContent = m.server || "PC conectada";
  $("#sesion-info").textContent =
    "Sesión web con " + (m.server || "tu PC") +
    (m.version ? " · servidor " + m.version : "") +
    ". El token vive solo en esta pestaña (sessionStorage).";
  $("#pair-error").textContent = "";
  mostrarVista("mandos");
  const r = await accion("catalog.list");
  if (r && r.ok && r.data && Array.isArray(r.data.remotes)) {
    catalogo = r.data.remotes;
    pintarCategorias();
    pintarMandos();
  } else {
    $("#mandos-vacio").hidden = false;
    $("#mandos-vacio").textContent = "El servidor no devolvió el catálogo.";
  }
  cargarMonitores();
}

/* ---------- Vistas y barra ---------- */
const VISTAS = ["pair", "mandos", "mando", "trackpad", "teclado", "pantalla", "mas"];
function mostrarVista(nombre) {
  VISTAS.forEach((v) => $("#vista-" + v).classList.toggle("activa", v === nombre));
  document.querySelectorAll(".barra button").forEach((b) => {
    b.classList.toggle("activa", b.dataset.vista === nombre ||
      (nombre === "mando" && b.dataset.vista === "mandos") ||
      (nombre === "pair" && b.dataset.vista === "mandos"));
  });
  if (nombre !== "pantalla") pararPantallaLocal(true);
  window.scrollTo({ top: 0 });
}
const BARRA = [
  ["mandos", "grid", "Mandos"], ["trackpad", "mouse", "Trackpad"],
  ["teclado", "keyboard", "Teclado"], ["pantalla", "monitor", "Pantalla"],
  ["mas", "dots", "Más"]
];
document.querySelectorAll(".barra button").forEach((b) => {
  const def = BARRA.find((x) => x[0] === b.dataset.vista);
  b.innerHTML = icono(def[1]) + "<span>" + def[2] + "</span>";
  b.addEventListener("click", () => {
    if (!autenticado && b.dataset.vista !== "mandos") {
      toast("Primero empareja con tu PC."); mostrarVista("pair"); return;
    }
    mostrarVista(b.dataset.vista);
  });
});
document.querySelector("[data-volver]").innerHTML =
  icono("back") + "<span>Volver a mandos</span>";
document.querySelector("[data-volver]").addEventListener("click",
  () => mostrarVista("mandos"));
$("#icono-buscar").innerHTML = icono("search");

/* Tema claro/oscuro (oscuro ámbar por defecto) */
function pintarTema() {
  const claro = document.body.classList.contains("claro");
  $("#btn-tema").innerHTML = icono(claro ? "moon" : "sun");
}
if (localStorage.getItem("nexa-tema") === "claro") document.body.classList.add("claro");
pintarTema();
$("#btn-tema").addEventListener("click", () => {
  document.body.classList.toggle("claro");
  localStorage.setItem("nexa-tema",
    document.body.classList.contains("claro") ? "claro" : "oscuro");
  pintarTema();
});

/* ---------- Emparejamiento ---------- */
$("#btn-pair").addEventListener("click", () => {
  const codigo = $("#pair-codigo").value.trim();
  if (!/^\d{6}$/.test(codigo)) {
    $("#pair-error").textContent = "El código son 6 dígitos, tal como se ve en la PC.";
    return;
  }
  if (!conectado) { conectar(); toast("Conectando… vuelve a pulsar Emparejar."); return; }
  const nombre = $("#pair-nombre").value.trim() || "Navegador web";
  sessionStorage.setItem("nexa-device", nombre);
  const msg = { type: "pair", code: codigo, device: nombre };
  const clave = $("#pair-clave").value;
  if (clave) msg.password = clave;
  enviar(msg);
  estado("Emparejando…", "conectando");
});
$("#pair-codigo").addEventListener("keydown", (e) => {
  if (e.key === "Enter") $("#btn-pair").click();
});
$("#btn-reconectar").addEventListener("click", conectar);
$("#btn-salir").addEventListener("click", () => {
  sessionStorage.removeItem("nexa-token");
  autenticado = false;
  estado("Sin sesión", "desconectado");
  mostrarVista("pair");
  toast("Sesión web cerrada en esta pestaña.");
});

/* ---------- Catálogo ---------- */
function pintarCategorias() {
  const cats = ["Todas", ...new Set(catalogo.map((m) => m.category))];
  const caja = $("#categorias");
  caja.innerHTML = "";
  cats.forEach((c) => {
    const b = document.createElement("button");
    b.type = "button";
    b.className = "chip" + (c === categoriaActiva ? " activa" : "");
    b.textContent = c;
    b.addEventListener("click", () => {
      categoriaActiva = c; pintarCategorias(); pintarMandos();
    });
    caja.appendChild(b);
  });
}
function pintarMandos() {
  const q = $("#buscar").value.trim().toLowerCase();
  const lista = catalogo.filter((m) =>
    (categoriaActiva === "Todas" || m.category === categoriaActiva) &&
    (!q || (m.name + " " + m.category + " " + (m.description || ""))
      .toLowerCase().includes(q)));
  const rejilla = $("#rejilla-mandos");
  rejilla.innerHTML = "";
  lista.forEach((m) => {
    const b = document.createElement("button");
    b.type = "button";
    b.className = "tarjeta-mando";
    b.innerHTML = '<span class="icono-caja">' + icono(m.icon) + "</span>" +
      "<strong></strong><small></small>";
    b.querySelector("strong").textContent = m.name;
    b.querySelector("small").textContent = m.description || m.category;
    b.addEventListener("click", () => abrirMando(m));
    rejilla.appendChild(b);
  });
  const vacio = $("#mandos-vacio");
  vacio.hidden = lista.length > 0;
  if (!lista.length) {
    vacio.textContent = autenticado
      ? "Ningún mando coincide con esa búsqueda."
      : "Empareja con tu PC para cargar el catálogo de mandos.";
  }
}
$("#buscar").addEventListener("input", pintarMandos);

const PANTALLA_A_VISTA = {
  trackpad: "trackpad", teclado: "teclado", "teclado-extendido": "teclado",
  numerico: "teclado", "enviar-texto": "teclado", scroll: "trackpad",
  pantalla: "pantalla", archivos: "mas", comando: "mas",
  rendimiento: "mas", lanzador: "mandos", portapapeles: "mas"
};
function abrirMando(m) {
  if (m.pantalla && PANTALLA_A_VISTA[m.pantalla] &&
      (!m.layout || !m.layout.length)) {
    mostrarVista(PANTALLA_A_VISTA[m.pantalla]);
    if (["archivos", "comando", "rendimiento", "portapapeles"].includes(m.pantalla)) {
      toast("«" + m.name + "» completo vive en la app; aquí tienes lo esencial en Más.");
    }
    return;
  }
  $("#mando-titulo").textContent = m.name;
  $("#mando-desc").textContent = m.description || "";
  pintarRejilla($("#mando-rejilla"), m.layout || []);
  mostrarVista("mando");
}

/* ---------- Rejilla de botones y acciones declarativas ---------- */
function pintarRejilla(contenedor, layout) {
  contenedor.innerHTML = "";
  layout.forEach((fila) => {
    const div = document.createElement("div");
    div.className = "fila-mando";
    (fila.row || []).forEach((b) => div.appendChild(botonMando(b)));
    contenedor.appendChild(div);
  });
}
function botonMando(b) {
  if (b.slider) {
    const caja = document.createElement("div");
    caja.className = "caja-deslizador";
    const lab = document.createElement("label");
    lab.textContent = b.label;
    const input = document.createElement("input");
    input.type = "range";
    input.min = b.slider.min; input.max = b.slider.max;
    input.value = Math.round((b.slider.min + b.slider.max) / 2);
    let anterior = Number(input.value);
    input.addEventListener("change", () => {
      const valor = Number(input.value);
      ejecutarDeslizador(b.slider.action, valor, anterior);
      anterior = valor;
    });
    lab.appendChild(input);
    caja.appendChild(lab);
    return caja;
  }
  const btn = document.createElement("button");
  btn.type = "button";
  btn.className = "btn-mando" + (b.span ? " span" + b.span : "");
  btn.innerHTML = icono(b.icon) + "<span></span>";
  btn.querySelector("span").textContent = b.label;
  btn.addEventListener("click", () => ejecutarAccion(b.action, b.label));
  return btn;
}
const CONFIRMAR = {
  "power.shutdown": "¿Apagar la PC ahora?",
  "power.restart": "¿Reiniciar la PC ahora?",
  "power.logoff": "¿Cerrar la sesión de la PC?"
};
function confirmar(titulo) {
  return new Promise((resolve) => {
    $("#modal-titulo").textContent = titulo;
    $("#modal-texto").textContent =
      "Esto actúa sobre tu PC de verdad. Si tienes trabajo sin guardar, guárdalo primero.";
    $("#modal").hidden = false;
    const cerrar = (v) => {
      $("#modal").hidden = true;
      $("#modal-si").onclick = $("#modal-no").onclick = null;
      resolve(v);
    };
    $("#modal-si").onclick = () => cerrar(true);
    $("#modal-no").onclick = () => cerrar(false);
  });
}
async function ejecutarAccion(a, etiqueta) {
  if (!a) return;
  switch (a.type) {
    case "key": return accion("keyboard.key", { key: a.key });
    case "combo": return accion("keyboard.combo", { keys: a.keys });
    case "text": return accion("keyboard.text", { text: a.text });
    case "media": return accion("keyboard.key", { key: a.key });
    case "launch": case "url": return accion("launch", { target: a.target });
    case "server": {
      if (CONFIRMAR[a.action] && !(await confirmar(CONFIRMAR[a.action]))) return;
      const r = await accion(a.action, a.params || {});
      if (r && r.ok && a.action === "clipboard.get" && r.data) {
        toast("Portapapeles: " + String(r.data.text || "(vacío)").slice(0, 120));
      }
      if (r && r.ok && etiqueta) toast(etiqueta + ": hecho.");
      return r;
    }
    default: toast("Acción no conocida: " + a.type);
  }
}
function ejecutarDeslizador(a, valor, anterior) {
  if (!a) return;
  if (a.type === "media" && (a.key === "volup" || a.key === "voldown")) {
    const pasos = Math.min(20, Math.abs(Math.round((valor - anterior) / 5)));
    const tecla = valor >= anterior ? "volup" : "voldown";
    for (let i = 0; i < pasos; i++) accion("keyboard.key", { key: tecla });
  } else if (a.type === "server") {
    accion(a.action, Object.assign({}, a.params, { value: valor }));
  } else {
    ejecutarAccion(a);
  }
}

/* Más: multimedia + energía (rejillas propias, mismo formato) */
pintarRejilla($("#mas-multimedia"), [
  { row: [
    { label: "Anterior", icon: "prev", action: { type: "media", key: "prev" } },
    { label: "Reproducir/Pausa", icon: "play", span: 2,
      action: { type: "media", key: "playpause" } },
    { label: "Siguiente", icon: "next", action: { type: "media", key: "next" } } ] },
  { row: [
    { label: "Volumen −", icon: "volume-down", action: { type: "media", key: "voldown" } },
    { label: "Silencio", icon: "mute", action: { type: "media", key: "mute" } },
    { label: "Volumen +", icon: "volume", action: { type: "media", key: "volup" } } ] },
  { row: [ { label: "Volumen",
             slider: { min: 0, max: 100, action: { type: "media", key: "volup" } } } ] }
]);
pintarRejilla($("#mas-energia"), [
  { row: [
    { label: "Bloquear", icon: "lock", action: { type: "server", action: "power.lock" } },
    { label: "Apagar monitor", icon: "monitor",
      action: { type: "server", action: "power.monitorOff" } } ] },
  { row: [
    { label: "Dormir", icon: "moon", action: { type: "server", action: "power.sleep" } },
    { label: "Hibernar", icon: "moon", action: { type: "server", action: "power.hibernate" } } ] },
  { row: [
    { label: "Cerrar sesión", icon: "logout",
      action: { type: "server", action: "power.logoff", params: { confirm: true } } },
    { label: "Reiniciar", icon: "restart",
      action: { type: "server", action: "power.restart", params: { confirm: true } } },
    { label: "Apagar", icon: "power",
      action: { type: "server", action: "power.shutdown", params: { confirm: true } } } ] }
]);

/* ---------- Trackpad ---------- */
(function trackpad() {
  const el = $("#trackpad");
  const punteros = new Map();
  let inicio = 0, movido = 0, ultimoScroll = 0, ultimaDistancia = 0, dosDedos = false;
  const sensibilidad = () => Number($("#sensibilidad").value) / 10;
  el.addEventListener("pointerdown", (e) => {
    el.setPointerCapture(e.pointerId);
    punteros.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (punteros.size === 1) { inicio = Date.now(); movido = 0; dosDedos = false; }
    if (punteros.size === 2) {
      dosDedos = true;
      const [a, b] = [...punteros.values()];
      ultimaDistancia = Math.hypot(a.x - b.x, a.y - b.y);
      ultimoScroll = (a.y + b.y) / 2;
    }
    el.classList.add("tocando");
  });
  el.addEventListener("pointermove", (e) => {
    const p = punteros.get(e.pointerId);
    if (!p) return;
    const dx = e.clientX - p.x, dy = e.clientY - p.y;
    p.x = e.clientX; p.y = e.clientY;
    if (punteros.size === 1) {
      movido += Math.abs(dx) + Math.abs(dy);
      if (dx || dy) {
        accion("mouse.move", {
          dx: Math.round(dx * sensibilidad()),
          dy: Math.round(dy * sensibilidad())
        });
      }
    } else if (punteros.size === 2) {
      const [a, b] = [...punteros.values()];
      const distancia = Math.hypot(a.x - b.x, a.y - b.y);
      const centroY = (a.y + b.y) / 2;
      movido += Math.abs(centroY - ultimoScroll);
      if (Math.abs(distancia - ultimaDistancia) > 24) {
        accion("mouse.scroll", { dy: distancia > ultimaDistancia ? 120 : -120,
                                 dx: 0, zoom: true });
        ultimaDistancia = distancia;
      } else if (Math.abs(centroY - ultimoScroll) > 6) {
        accion("mouse.scroll", { dy: Math.round((ultimoScroll - centroY) * 3),
                                 dx: 0, zoom: false });
        ultimoScroll = centroY;
      }
    }
  });
  const soltar = (e) => {
    const eraToque = Date.now() - inicio < 280 && movido < 12;
    punteros.delete(e.pointerId);
    if (!punteros.size) {
      el.classList.remove("tocando");
      if (eraToque) {
        accion("mouse.click", { button: dosDedos ? "right" : "left", count: 1 });
      }
    }
  };
  el.addEventListener("pointerup", soltar);
  el.addEventListener("pointercancel", soltar);
  el.addEventListener("wheel", (e) => {
    e.preventDefault();
    accion("mouse.scroll", { dy: Math.round(-e.deltaY), dx: Math.round(e.deltaX),
                             zoom: e.ctrlKey });
  }, { passive: false });
  document.querySelectorAll("[data-click]").forEach((b) =>
    b.addEventListener("click", () =>
      accion("mouse.click", { button: b.dataset.click, count: 1 })));
})();

/* ---------- Teclado ---------- */
function teclaBoton(etiqueta, alPulsar) {
  const b = document.createElement("button");
  b.type = "button";
  b.className = "tecla";
  b.textContent = etiqueta;
  b.addEventListener("click", alPulsar);
  return b;
}
function pulsarTecla(key) {
  if (modificadores.size) {
    accion("keyboard.combo", { keys: [...modificadores, key] });
    modificadores.clear();
    document.querySelectorAll("#modificadores .tecla")
      .forEach((b) => b.classList.remove("armada"));
  } else {
    accion("keyboard.key", { key });
  }
}
[["Esc", "esc"], ["Tab", "tab"], ["Espacio", "space"], ["Enter", "enter"],
 ["Borrar", "backspace"], ["Supr", "delete"], ["Inicio", "home"], ["Fin", "end"],
 ["RePág", "pageup"], ["AvPág", "pagedown"], ["Arriba", "up"], ["Abajo", "down"],
 ["Izquierda", "left"], ["Derecha", "right"], ["Win", "win"], ["Menú", "menu"]
].forEach(([et, k]) => $("#teclas-especiales").appendChild(
  teclaBoton(et, () => pulsarTecla(k))));
[["Ctrl", "ctrl"], ["Alt", "alt"], ["Shift", "shift"], ["Win", "win"]]
  .forEach(([et, k]) => {
    const b = teclaBoton(et, () => {
      if (modificadores.has(k)) modificadores.delete(k); else modificadores.add(k);
      b.classList.toggle("armada", modificadores.has(k));
    });
    $("#modificadores").appendChild(b);
  });
for (let i = 1; i <= 12; i++) {
  $("#teclas-f").appendChild(teclaBoton("F" + i, () => pulsarTecla("f" + i)));
}
["7", "8", "9", "4", "5", "6", "1", "2", "3", "0", ".", "enter"].forEach((k) => {
  $("#teclas-num").appendChild(teclaBoton(k === "enter" ? "Enter" : k, () => {
    if (k === "enter") pulsarTecla("enter");
    else accion("keyboard.text", { text: k });
  }));
});
$("#btn-enviar-texto").addEventListener("click", async () => {
  const texto = $("#texto").value;
  if (!texto) { toast("Escribe algo primero."); return; }
  await accion("keyboard.text", { text: texto });
  toast("Texto enviado.");
});
$("#btn-enviar-enter").addEventListener("click", async () => {
  const texto = $("#texto").value;
  if (texto) await accion("keyboard.text", { text: texto });
  await accion("keyboard.key", { key: "enter" });
  $("#texto").value = "";
});

/* ---------- Pantalla en vivo ---------- */
let pantallaActiva = false;
async function cargarMonitores() {
  const r = await accion("screen.list");
  if (r && r.ok && r.data && Array.isArray(r.data.monitors) && r.data.monitors.length) {
    const sel = $("#pantalla-monitor");
    sel.innerHTML = "";
    r.data.monitors.forEach((mon) => {
      const o = document.createElement("option");
      o.value = mon.index;
      o.textContent = (mon.name || "Monitor " + (mon.index + 1)) +
        (mon.primary ? " (principal)" : "");
      sel.appendChild(o);
    });
  }
}
$("#btn-pantalla-iniciar").addEventListener("click", async () => {
  const r = await accion("screen.start", {
    monitor: Number($("#pantalla-monitor").value),
    quality: Number($("#pantalla-calidad").value),
    scale: Number($("#pantalla-escala").value),
    fps: 8
  });
  if (r && r.ok) {
    pantallaActiva = true;
    $("#frame-vacio").textContent = "Esperando imagen de la PC…";
  }
});
function pararPantallaLocal(soloSiActiva) {
  if (!pantallaActiva) return;
  pantallaActiva = false;
  if (autenticado) accion("screen.stop");
  $("#frame").classList.remove("visible");
  $("#frame-vacio").hidden = false;
  $("#frame-vacio").textContent =
    "Pulsa «Ver pantalla» para empezar. Toca la imagen para hacer clic ahí mismo.";
}
$("#btn-pantalla-parar").addEventListener("click", () => pararPantallaLocal());
function pintarFrame(m) {
  if (!m.jpeg) return;
  const img = $("#frame");
  img.src = "data:image/jpeg;base64," + m.jpeg;
  img.classList.add("visible");
  $("#frame-vacio").hidden = true;
  pantallaActiva = true;
}
(function clicEnPantalla() {
  const img = $("#frame");
  let ultimo = 0;
  const posicion = (e) => {
    const r = img.getBoundingClientRect();
    return { x: Math.min(1, Math.max(0, (e.clientX - r.left) / r.width)),
             y: Math.min(1, Math.max(0, (e.clientY - r.top) / r.height)) };
  };
  img.addEventListener("pointerdown", async (e) => {
    const p = posicion(e);
    await accion("mouse.moveTo", p);
    accion("mouse.click", { button: e.button === 2 ? "right" : "left", count: 1 });
  });
  img.addEventListener("pointermove", (e) => {
    if (!e.buttons) return;
    const ahora = Date.now();
    if (ahora - ultimo < 90) return;
    ultimo = ahora;
    accion("mouse.moveTo", posicion(e));
  });
  img.addEventListener("contextmenu", (e) => e.preventDefault());
})();

/* ---------- Arranque ---------- */
pintarMandos();
if (esArchivo) {
  mostrarVista("pair");
  conectar();
} else {
  conectar();
}
