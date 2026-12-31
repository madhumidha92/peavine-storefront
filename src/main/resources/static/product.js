import {add} from '/pickup-store.mjs?v=6';
const button=document.querySelector('[data-add]');
if(button)button.onclick=()=>{
 document.querySelector('#feedback').textContent=add(button.dataset.add)?'Added to your pickup list.':'Pickup limit reached. Review your list.';
};
