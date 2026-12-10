"use strict";
const root = document.querySelector("#root");
const navLabels = ["Витрина", "Розы", "Букеты", "Клубника"];
const products = [
  [{name:"Розовое утро",price:2400},{name:"Белая весна",price:2900}],
  [{name:"Алые розы",price:3100},{name:"Нежный бутон",price:2700}],
  [{name:"Солнечный букет",price:3200},{name:"Цветочная открытка",price:2500}],
  [{name:"Клубничный комплимент",price:2300},{name:"Ягодный букет",price:3500}]
];
let category=0, selected=null, basket=null, qty=1;
function render(html){root.innerHTML=html; window.scrollTo({top:0,behavior:"instant"});}
const at = id => root.querySelector('[data-testid="'+id+'"]');
const click = (id, fn) => at(id).addEventListener("click",fn);
const url = new URL(location.href);
const query = url.searchParams.get("q");
if (url.searchParams.get("view") === "shop") shop(); else if(query !== null) results(query,url.searchParams.get("page")==="2"?2:1); else search();

function search(){
  render('<h1>Поиск</h1><p class="muted">Учебная копия выдачи. Не отправляет запросов в Яндекс или Дзен.</p><form action="/fixture.html"><label>Поисковый запрос<input type="search" name="q" data-testid="query" required></label><p><button data-testid="search-submit">Найти</button></p></form>');
}
function results(q,page){
  render('<article data-testid="results"><h1>Результаты поиска</h1><p id="query-label"></p><p>Страница '+page+' из 2</p><ol><li>Справочник цветочных магазинов (макет)</li><li>Обзор букетов (макет)</li>'+ (page===2?'<li><a href="/fixture.html?view=shop" data-domain="pervomai-172.ru" data-testid="result-target">Марина Цветы · pervomai-172.ru</a></li>':'')+'</ol>' +(page===1?'<a class="button" data-testid="next">Следующая страница</a>':'')+'</article>');
  document.querySelector("#query-label").textContent=q;
  if(page===1) at("next").href="/fixture.html?"+new URLSearchParams({q,page:"2"});
}
function shop(){
  render('<h1 data-testid="shop">'+navLabels[category]+'</h1><div class="row"><nav data-testid="menu" aria-label="Каталог">'+navLabels.map((s,i)=>'<button'+(i===category?' aria-current="page"':'')+'>'+s+'</button>').join('')+'</nav><button data-testid="cart-icon" aria-label="Корзина">🛒 Корзина</button></div><div class="browse"><section class="grid">'+products[category].map(p=>'<article><span aria-hidden="true" class="flower">❀</span><h2>'+p.name+'</h2><p>'+p.price+' ₽</p><button data-testid="product">Заказать</button></article>').join('')+'</section><section><h2>О разделе</h2><p>Макет каталога для проверки навигации и прокрутки.</p></section><section><h2>Условия доставки</h2><p>Доставка по городу и за город.</p></section></div>');
  at("menu").querySelectorAll("button").forEach((el,i)=>el.onclick=()=>{category=i;shop()});
  root.querySelectorAll('[data-testid="product"]').forEach((el,i)=>el.onclick=()=>{selected=products[category][i]; detail()});
  click("cart-icon", cart);
}
function detail(){
  render('<div class="browse" data-testid="product-detail"><p class="flower" aria-hidden="true">❀</p><h1>'+selected.name+'</h1><p><span data-testid="unit-price">'+selected.price+'</span> ₽</p><div class="row"><button data-testid="add">Добавить в корзину</button><button data-testid="cart-icon" aria-label="Корзина">🛒 Корзина</button></div><section><h2>Состав</h2><p>Демонстрационная композиция для локального теста.</p></section><section><h2>Упаковка и доставка</h2><p>Ни один заказ не передаётся наружу.</p></section></div>');
  click("add",()=>{basket=selected;qty=1;at("add").textContent="Добавлено";at("add").disabled=true});
  click("cart-icon",cart);
}
function cart(){
  render('<article data-testid="cart"><h1>Корзина</h1>'+(basket?'<h2>'+basket.name+'</h2><p>Цена за штуку: <span data-testid="unit-price">'+basket.price+'</span> ₽</p><label>Количество<input data-testid="quantity" type="number" min="1" max="99" value="'+qty+'"></label><p>Итого: <strong data-testid="total">'+(qty*basket.price)+'</strong> ₽</p><div class="row"><button data-testid="remove">Удалить</button><button data-testid="checkout">Оформить заказ</button></div>':'<p data-testid="cart-empty">Корзина пуста</p>')+'</article>');
  if (!basket) return;
  at("quantity").addEventListener("input",()=>{const q=Number(at("quantity").value); if(Number.isInteger(q)&&q>=1&&q<=99){qty=q;at("total").textContent=String(qty*basket.price)}});
  click("remove",()=>{basket=null;cart()});click("checkout",checkout);
}
function field(key,label,type="text"){return '<label>'+label+'<input name="'+key+'" data-testid="'+key+'" type="'+type+'" required></label>';}
function checkout(){
  render('<h1>Оформление заказа</h1><form class="card" data-testid="form"><div class="grid">'+field("name","Ваше имя:")+field("email","Ваш Email:","email")+field("phone","Ваш телефон:","tel")+
   '<label>Доставка<select name="delivery" data-testid="delivery" required><option value="" selected disabled>Выберите доставку</option><option value="pickup">Самовывоз</option><option value="city">По Пятигорску</option><option value="region">За город</option></select></label>'+
   field("date","Дата (ДД-ММ-ГГГГ)")+'<label>Время<select name="time" data-testid="time" required><option value="" selected disabled>Выберите время</option><option value="morning">09:00–12:00</option><option value="day">12:00–16:00</option><option value="evening">16:00–20:00</option></select></label>'+
   field("recipient","Имя получателя")+field("recipient-phone","Телефон получателя","tel")+field("address","Адрес получателя")+'<label>Текст к бесплатной открытке<textarea name="card" data-testid="card"></textarea></label></div>'+
   '<label class="check"><input type="checkbox" name="privacy" data-testid="privacy"> Я даю согласие на обработку своих персональных данных</label>'+
   '<label class="check"><input type="checkbox" name="terms" data-testid="terms"> Ознакомлен и согласен с условиями публичной оферты</label>'+
   '<p class="error" role="alert" data-testid="order-error" hidden></p><button data-testid="place-order">Оформить заказ</button></form>');
  at("form").addEventListener("submit",async event=>{
    event.preventDefault();
    const error=at("order-error"), button=at("place-order");
    error.hidden=true;
    if(!at("privacy").checked || !at("terms").checked){
      error.textContent=!at("privacy").checked?"Нужно согласие на обработку персональных данных.":"Нужно согласие с условиями публичной оферты.";
      error.hidden=false;return;
    }
    button.disabled=true;
    try{
      const data=Object.fromEntries(new FormData(event.currentTarget));
      const response=await fetch("/fixture-api/orders",{method:"POST", headers:{"Content-Type":"application/json"},body:JSON.stringify(data)});
      if(!response.ok) throw new Error("Стенд отклонил форму. HTTP "+response.status);
      const body=await response.json();
      render('<article><h1 data-testid="order-success"></h1><p>Запись не сохраняется и не отправляется в реальный магазин.</p></article>');
      at("order-success").textContent="Тестовый заказ принят: "+body.id;
    } catch(ex) {error.textContent=ex.message;error.hidden=false;button.disabled=false;}
  });
}
