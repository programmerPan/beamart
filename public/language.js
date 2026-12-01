// Language preference belongs to this browser, not the shared projector state.
const StudioLanguage=(()=>{
  const key='beamart.language';
  let selected='';
  try{selected=localStorage.getItem(key)||''}catch(e){}
  const detected=()=>/^zh(?:-|$)/i.test((navigator.languages&&navigator.languages[0])||navigator.language||'en')?'zh':'en';
  return {
    get:()=>['en','zh'].includes(selected)?selected:detected(),
    set:value=>{selected=['en','zh'].includes(value)?value:'';try{if(selected)localStorage.setItem(key,selected);else localStorage.removeItem(key)}catch(e){}}
  };
})();
