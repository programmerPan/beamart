(()=>{
  const items=[['deviceSection','Device connection'],['supportSection','Help & Support'],['updateTitle','Software update']];
  items.forEach(([id,title])=>{
    const node=id==='updateTitle'?document.getElementById('updateTitle')?.closest('section'):document.getElementById(id);
    if(!node||node.dataset.collapsible)return;
    node.dataset.collapsible='1';const details=document.createElement('details');details.className='collapsible-panel';
    // Keep section and title IDs: the controller and OTA scripts update them.
    const heading=node.querySelector('h2');
    const summary=document.createElement('summary');
    if(heading){summary.id=heading.id;summary.textContent=heading.textContent;heading.remove()}
    else summary.textContent=title;
    details.appendChild(summary);
    [...node.childNodes].forEach(child=>details.appendChild(child));
    node.appendChild(details);
  });
})();
